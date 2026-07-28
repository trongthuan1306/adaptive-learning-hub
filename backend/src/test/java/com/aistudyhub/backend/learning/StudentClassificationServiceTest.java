package com.aistudyhub.backend.learning;

import com.aistudyhub.backend.entity.*;
import com.aistudyhub.backend.enums.*;
import com.aistudyhub.backend.repository.*;
import com.aistudyhub.backend.service.StudentClassificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentClassificationServiceTest {

    @Mock QuizAttemptRepository attemptRepository;
    @Mock StudentSkillMasteryRepository masteryRepository;
    @Mock CourseLessonRepository lessonRepository;
    @Mock LessonProgressRepository lessonProgressRepository;
    @Mock StudentCourseClassificationRepository classificationRepository;
    @Mock StudentClassificationHistoryRepository historyRepository;

    private StudentClassificationService service;
    private User student;
    private Course course;

    @BeforeEach
    void setUp() {
        service = new StudentClassificationService(
                attemptRepository,
                masteryRepository,
                lessonRepository,
                lessonProgressRepository,
                classificationRepository,
                historyRepository
        );
        student = User.builder().id(2L).role(UserRole.USER).fullName("Student").build();
        course = Course.builder().id(10L).title("Course").build();
        when(classificationRepository.save(any(StudentCourseClassification.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void insufficientEvidenceKeepsStudentUnassessed() {
        when(attemptRepository.findByStudent_IdAndQuiz_Course_IdOrderByStartedAtDesc(2L, 10L))
                .thenReturn(List.of(attempt(85)));
        when(masteryRepository
                .findByStudent_IdAndCourseSkill_Course_IdAndCourseSkill_StatusOrderByMasteryScoreAsc(
                        2L,
                        10L,
                        CourseSkillStatus.ACTIVE
                ))
                .thenReturn(List.of(mastery(20L, 85, 3, 2)));
        when(lessonRepository
                .findByModule_Course_IdAndStatusOrderByModule_PositionAscPositionAsc(
                        10L,
                        LessonStatus.PUBLISHED
                )).thenReturn(List.of());
        when(classificationRepository.findByStudent_IdAndCourse_Id(2L, 10L))
                .thenReturn(Optional.empty());

        StudentCourseClassification result =
                service.recalculate(student, course, LocalDateTime.now());

        assertThat(result.getClassification()).isEqualTo(StudentClassification.UNASSESSED);
        assertThat(result.getReason()).contains("Insufficient evidence");
        assertThat(result.getCompletedQuizCount()).isEqualTo(1);
        assertThat(result.getAssessedSkillCount()).isEqualTo(1);
        assertThat(result.getAnsweredQuestionCount()).isEqualTo(5);
        verify(historyRepository, never()).save(any());
    }

    @Test
    void enoughStrongEvidenceClassifiesAdvancedAndCreatesHistory() {
        CourseLesson firstLesson = lesson(40L);
        CourseLesson secondLesson = lesson(41L);
        when(attemptRepository.findByStudent_IdAndQuiz_Course_IdOrderByStartedAtDesc(2L, 10L))
                .thenReturn(List.of(attempt(90)));
        when(masteryRepository
                .findByStudent_IdAndCourseSkill_Course_IdAndCourseSkill_StatusOrderByMasteryScoreAsc(
                        2L,
                        10L,
                        CourseSkillStatus.ACTIVE
                ))
                .thenReturn(List.of(
                        mastery(20L, 90, 3, 0),
                        mastery(21L, 90, 3, 0)
                ));
        when(lessonRepository
                .findByModule_Course_IdAndStatusOrderByModule_PositionAscPositionAsc(
                        10L,
                        LessonStatus.PUBLISHED
                )).thenReturn(List.of(firstLesson, secondLesson));
        when(lessonProgressRepository.findByLearner_IdAndLesson_IdIn(
                2L,
                List.of(40L, 41L)
        )).thenReturn(List.of(
                LessonProgress.builder().lesson(firstLesson).learner(student).build(),
                LessonProgress.builder().lesson(secondLesson).learner(student).build()
        ));
        when(classificationRepository.findByStudent_IdAndCourse_Id(2L, 10L))
                .thenReturn(Optional.empty());

        StudentCourseClassification result =
                service.recalculate(student, course, LocalDateTime.now());

        assertThat(result.getClassification()).isEqualTo(StudentClassification.ADVANCED);
        assertThat(result.getOverallScore()).isEqualTo(91);
        ArgumentCaptor<StudentClassificationHistory> history =
                ArgumentCaptor.forClass(StudentClassificationHistory.class);
        verify(historyRepository).save(history.capture());
        assertThat(history.getValue().getPreviousClassification())
                .isEqualTo(StudentClassification.UNASSESSED);
        assertThat(history.getValue().getCurrentClassification())
                .isEqualTo(StudentClassification.ADVANCED);
    }

    @Test
    void hysteresisPreventsAverageStudentFlappingAtFiftyPointBoundary() {
        StudentCourseClassification current = StudentCourseClassification.builder()
                .student(student)
                .course(course)
                .classification(StudentClassification.AVERAGE)
                .build();
        when(attemptRepository.findByStudent_IdAndQuiz_Course_IdOrderByStartedAtDesc(2L, 10L))
                .thenReturn(List.of(attempt(50)));
        when(masteryRepository
                .findByStudent_IdAndCourseSkill_Course_IdAndCourseSkill_StatusOrderByMasteryScoreAsc(
                        2L,
                        10L,
                        CourseSkillStatus.ACTIVE
                ))
                .thenReturn(List.of(
                        mastery(20L, 50, 3, 0),
                        mastery(21L, 50, 3, 0)
                ));
        when(lessonRepository
                .findByModule_Course_IdAndStatusOrderByModule_PositionAscPositionAsc(
                        10L,
                        LessonStatus.PUBLISHED
                )).thenReturn(List.of());
        when(classificationRepository.findByStudent_IdAndCourse_Id(2L, 10L))
                .thenReturn(Optional.of(current));

        StudentCourseClassification result =
                service.recalculate(student, course, LocalDateTime.now());

        assertThat(result.getOverallScore()).isEqualTo(45);
        assertThat(result.getClassification()).isEqualTo(StudentClassification.AVERAGE);
        verify(historyRepository, never()).save(any());
    }

    private QuizAttempt attempt(double percentage) {
        return QuizAttempt.builder()
                .quiz(Quiz.builder().course(course).build())
                .student(student)
                .status("SUBMITTED")
                .percentage(percentage)
                .startedAt(LocalDateTime.now())
                .build();
    }

    private StudentSkillMastery mastery(
            Long skillId,
            double score,
            int correct,
            int incorrect
    ) {
        CourseSkill skill = CourseSkill.builder().id(skillId).course(course).build();
        return StudentSkillMastery.builder()
                .student(student)
                .courseSkill(skill)
                .masteryScore(score)
                .assessmentCount(1)
                .correctCount(correct)
                .incorrectCount(incorrect)
                .lastAssessedAt(LocalDateTime.now())
                .build();
    }

    private CourseLesson lesson(Long id) {
        return CourseLesson.builder().id(id).build();
    }
}
