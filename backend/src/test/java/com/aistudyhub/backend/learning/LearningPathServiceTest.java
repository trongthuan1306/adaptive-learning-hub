package com.aistudyhub.backend.learning;

import com.aistudyhub.backend.entity.*;
import com.aistudyhub.backend.enums.*;
import com.aistudyhub.backend.repository.*;
import com.aistudyhub.backend.service.CurrentUserService;
import com.aistudyhub.backend.service.LearningPathService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LearningPathServiceTest {

    @Mock CurrentUserService currentUserService;
    @Mock CourseRepository courseRepository;
    @Mock CourseEnrollmentRepository enrollmentRepository;
    @Mock CourseModuleRepository moduleRepository;
    @Mock CourseLessonRepository lessonRepository;
    @Mock LessonProgressRepository lessonProgressRepository;
    @Mock CourseLearningStrategyRepository strategyRepository;
    @Mock StudentCourseClassificationRepository classificationRepository;
    @Mock StudentSkillMasteryRepository masteryRepository;
    @Mock CourseSkillRepository skillRepository;
    @Mock CourseSkillCoverageRepository coverageRepository;
    @Mock CourseSkillCoverageChunkRepository coverageChunkRepository;
    @Mock DocumentChunkRepository chunkRepository;
    @Mock QuizAttemptAnswerRepository answerRepository;
    @Mock LearningPathRepository pathRepository;
    @Mock LearningPathTargetSkillRepository targetSkillRepository;
    @Mock LearningPathActivityRepository activityRepository;
    @Mock LearningPathActivitySkillRepository activitySkillRepository;
    @Mock LearningPathActivityChunkRepository activityChunkRepository;

    @InjectMocks
    LearningPathService service;

    private User student;
    private LearningPath path;
    private LearningPathActivity activity;

    @BeforeEach
    void setUp() {
        User teacher = User.builder()
                .id(1L)
                .role(UserRole.TEACHER)
                .fullName("Teacher")
                .build();
        student = User.builder()
                .id(2L)
                .role(UserRole.USER)
                .fullName("Student")
                .build();
        Course course = Course.builder()
                .id(10L)
                .title("Backend")
                .teacher(teacher)
                .build();
        path = LearningPath.builder()
                .id(20L)
                .course(course)
                .student(student)
                .classification(StudentClassification.AVERAGE)
                .scopeType(LearningPathScopeType.COURSE)
                .scopeTitle("Backend")
                .status(LearningPathStatus.PUBLISHED)
                .title("Personal path")
                .rationale("Practice")
                .targetMastery(80)
                .reviewRatio(35)
                .standardRatio(30)
                .challengeRatio(35)
                .difficulty(QuizDifficulty.MEDIUM)
                .finalQuizEnabled(true)
                .finalQuizQuestionCount(5)
                .finalEssayEnabled(false)
                .finalEssayQuestionCount(0)
                .dueAt(LocalDateTime.now().plusDays(2))
                .generatedAt(LocalDateTime.now())
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
        activity = LearningPathActivity.builder()
                .id(30L)
                .learningPath(path)
                .position(1)
                .type(LearningPathActivityType.STANDARD)
                .title("Practice")
                .objective("Apply")
                .instructions("Complete the activity")
                .completionCriteria("Submit work")
                .completed(false)
                .build();
    }

    @Test
    void studentCompletingLastActivityCompletesPersonalPath() {
        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(enrollmentRepository.existsByCourse_IdAndLearner_IdAndStatusNot(
                10L,
                2L,
                EnrollmentStatus.REMOVED
        )).thenReturn(true);
        when(pathRepository.findById(20L)).thenReturn(Optional.of(path));
        when(activityRepository.findById(30L)).thenReturn(Optional.of(activity));
        when(activityRepository.findByLearningPath_IdOrderByPositionAsc(20L))
                .thenReturn(List.of(activity));
        when(pathRepository.save(path)).thenReturn(path);
        when(targetSkillRepository.findByLearningPath_IdOrderByIdAsc(20L))
                .thenReturn(List.of());
        when(activitySkillRepository.findByActivity_IdOrderByCourseSkill_NameAsc(30L))
                .thenReturn(List.of());
        when(activityChunkRepository.findByActivity_IdOrderByChunk_ChunkIndexAsc(30L))
                .thenReturn(List.of());

        var result = service.completeActivity(10L, 20L, 30L);

        assertThat(result.status()).isEqualTo(LearningPathStatus.COMPLETED);
        assertThat(result.completedActivities()).isEqualTo(1);
        assertThat(activity.getCompleted()).isTrue();
        assertThat(path.getCompletedAt()).isNotNull();
    }
}
