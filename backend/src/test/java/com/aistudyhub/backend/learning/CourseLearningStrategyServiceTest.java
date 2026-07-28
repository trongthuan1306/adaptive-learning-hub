package com.aistudyhub.backend.learning;

import com.aistudyhub.backend.entity.*;
import com.aistudyhub.backend.enums.*;
import com.aistudyhub.backend.exception.ConflictException;
import com.aistudyhub.backend.repository.*;
import com.aistudyhub.backend.service.CourseLearningStrategyService;
import com.aistudyhub.backend.service.CurrentUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CourseLearningStrategyServiceTest {

    @Mock CourseRepository courseRepository;
    @Mock CourseEnrollmentRepository enrollmentRepository;
    @Mock CourseLearningStrategyRepository strategyRepository;
    @Mock StudentCourseClassificationRepository classificationRepository;
    @Mock CurrentUserService currentUserService;

    private CourseLearningStrategyService service;
    private User teacher;
    private Course course;

    @BeforeEach
    void setUp() {
        service = new CourseLearningStrategyService(
                courseRepository,
                enrollmentRepository,
                strategyRepository,
                classificationRepository,
                currentUserService
        );
        teacher = User.builder()
                .id(1L)
                .role(UserRole.TEACHER)
                .fullName("Teacher")
                .build();
        course = Course.builder()
                .id(10L)
                .title("Course")
                .teacher(teacher)
                .build();
        lenient().when(strategyRepository.saveAll(any())).thenAnswer(invocation -> {
            Iterable<CourseLearningStrategy> values = invocation.getArgument(0);
            return values;
        });
    }

    @Test
    void openingStrategiesCreatesExactlyThreeDefaultGroups() {
        ownedCourse();
        when(strategyRepository.findByCourse_Id(10L)).thenReturn(List.of());

        var result = service.getStrategies(10L);

        assertThat(result).hasSize(3);
        assertThat(result)
                .extracting("classification")
                .containsExactly(
                        StudentClassification.NEEDS_SUPPORT,
                        StudentClassification.AVERAGE,
                        StudentClassification.ADVANCED
                );
        assertThat(result)
                .extracting("difficulty")
                .containsExactly(
                        QuizDifficulty.EASY,
                        QuizDifficulty.MEDIUM,
                        QuizDifficulty.HARD
                );
    }

    @Test
    void unassessedGroupCannotHaveLearningStrategy() {
        assertThatThrownBy(() -> service.updateStrategy(
                10L,
                StudentClassification.UNASSESSED,
                null
        ))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Only");
    }

    @Test
    void overviewIncludesClassifiedAndUnassessedEnrolledStudents() {
        ownedCourse();
        when(strategyRepository.findByCourse_Id(10L)).thenReturn(List.of());
        User supportStudent = student(2L, "Support");
        User unassessedStudent = student(3L, "New Student");
        when(enrollmentRepository.findByCourse_IdAndStatusNotOrderByEnrolledAtAsc(
                10L,
                EnrollmentStatus.REMOVED
        )).thenReturn(List.of(
                enrollment(20L, supportStudent),
                enrollment(21L, unassessedStudent)
        ));
        when(classificationRepository.findByCourse_Id(10L)).thenReturn(List.of(
                StudentCourseClassification.builder()
                        .student(supportStudent)
                        .course(course)
                        .classification(StudentClassification.NEEDS_SUPPORT)
                        .overallScore(42.0)
                        .masteryAverage(40.0)
                        .recentQuizAverage(50.0)
                        .lessonCompletionPercentage(40.0)
                        .completedQuizCount(1)
                        .assessedSkillCount(2)
                        .answeredQuestionCount(5)
                        .reason("Needs more support")
                        .classifiedAt(LocalDateTime.now())
                        .build()
        ));

        var result = service.getClassificationOverview(10L);

        assertThat(result.totalStudents()).isEqualTo(2);
        var supportGroup = result.groups().stream()
                .filter(group ->
                        group.classification() == StudentClassification.NEEDS_SUPPORT)
                .findFirst()
                .orElseThrow();
        var unassessedGroup = result.groups().stream()
                .filter(group ->
                        group.classification() == StudentClassification.UNASSESSED)
                .findFirst()
                .orElseThrow();
        assertThat(supportGroup.members())
                .extracting("studentId")
                .containsExactly(2L);
        assertThat(unassessedGroup.members())
                .extracting("studentId")
                .containsExactly(3L);
    }

    private void ownedCourse() {
        when(currentUserService.getCurrentUser()).thenReturn(teacher);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
    }

    private User student(Long id, String name) {
        return User.builder()
                .id(id)
                .role(UserRole.USER)
                .fullName(name)
                .email(name.toLowerCase().replace(" ", "") + "@test.com")
                .build();
    }

    private CourseEnrollment enrollment(Long id, User student) {
        return CourseEnrollment.builder()
                .id(id)
                .course(course)
                .learner(student)
                .status(EnrollmentStatus.ACTIVE)
                .build();
    }
}
