package com.aistudyhub.backend.learning;

import com.aistudyhub.backend.dto.courseessay.CourseEssayDtos.*;
import com.aistudyhub.backend.entity.*;
import com.aistudyhub.backend.enums.*;
import com.aistudyhub.backend.repository.*;
import com.aistudyhub.backend.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CourseEssayServiceTest {
    @Mock CurrentUserService currentUserService;
    @Mock CourseRepository courseRepository;
    @Mock CourseEnrollmentRepository enrollmentRepository;
    @Mock CourseSkillRepository skillRepository;
    @Mock CourseModuleRepository moduleRepository;
    @Mock CourseLessonRepository lessonRepository;
    @Mock DocumentChunkRepository chunkRepository;
    @Mock QuizRepository quizRepository;
    @Mock LearningPathRepository learningPathRepository;
    @Mock QuizQuestionRepository questionRepository;
    @Mock QuizAttemptRepository attemptRepository;
    @Mock QuizAttemptAnswerRepository answerRepository;
    @Mock EssayRubricRepository rubricRepository;
    @Mock EssayRubricCriterionRepository criterionRepository;
    @Mock EssayGradingResultRepository gradingRepository;
    @Mock EssayCriterionGradeRepository criterionGradeRepository;
    @Mock EssayGradeRevisionRepository revisionRepository;
    @Mock StudentSkillMasteryRepository masteryRepository;
    @Mock StudentClassificationService classificationService;

    private CourseEssayService service;
    private User teacher;
    private User student;
    private Course course;
    private Quiz essay;
    private QuizAttempt attempt;
    private QuizAttemptAnswer answer;
    private EssayGradingResult grading;
    private EssayCriterionGrade criterionGrade;

    @BeforeEach
    void setUp() {
        service = new CourseEssayService(
                currentUserService,
                courseRepository,
                enrollmentRepository,
                skillRepository,
                moduleRepository,
                lessonRepository,
                chunkRepository,
                quizRepository,
                learningPathRepository,
                questionRepository,
                attemptRepository,
                answerRepository,
                rubricRepository,
                criterionRepository,
                gradingRepository,
                criterionGradeRepository,
                revisionRepository,
                masteryRepository,
                classificationService,
                new ObjectMapper()
        );
        teacher = User.builder()
                .id(1L)
                .role(UserRole.TEACHER)
                .fullName("Teacher")
                .build();
        student = User.builder()
                .id(2L)
                .role(UserRole.USER)
                .fullName("Student")
                .build();
        course = Course.builder()
                .id(10L)
                .title("Course")
                .teacher(teacher)
                .build();
        CourseSkill skill = CourseSkill.builder()
                .id(11L)
                .course(course)
                .name("Critical thinking")
                .status(CourseSkillStatus.ACTIVE)
                .build();
        essay = Quiz.builder()
                .id(20L)
                .course(course)
                .user(teacher)
                .title("Essay")
                .quizType(QuizType.ESSAY)
                .difficulty(QuizDifficulty.MEDIUM)
                .questionCount(1)
                .reviewEnabled(true)
                .build();
        QuizQuestion question = QuizQuestion.builder()
                .id(30L)
                .quiz(essay)
                .questionText("Explain")
                .referenceAnswer("Reference")
                .points(10)
                .courseSkill(skill)
                .build();
        essay.setQuestions(List.of(question));
        attempt = QuizAttempt.builder()
                .id(40L)
                .quiz(essay)
                .student(student)
                .status("NEEDS_REVIEW")
                .startedAt(LocalDateTime.now().minusMinutes(10))
                .submittedAt(LocalDateTime.now())
                .build();
        answer = QuizAttemptAnswer.builder()
                .id(50L)
                .attempt(attempt)
                .question(question)
                .answerText("Student response")
                .build();
        EssayRubric rubric = EssayRubric.builder()
                .id(60L)
                .question(question)
                .version(1)
                .totalPoints(10)
                .active(true)
                .build();
        EssayRubricCriterion criterion = EssayRubricCriterion.builder()
                .id(70L)
                .rubric(rubric)
                .courseSkill(skill)
                .name("Reasoning")
                .description("Uses valid reasoning")
                .maxPoints(10)
                .position(1)
                .build();
        grading = EssayGradingResult.builder()
                .id(80L)
                .answer(answer)
                .status(EssayGradingStatus.AI_GRADED)
                .aiTotalScore(6.0)
                .finalTotalScore(6.0)
                .aiOverallFeedback("AI overall")
                .finalOverallFeedback("AI overall")
                .aiConfidence(0.8)
                .build();
        criterionGrade = EssayCriterionGrade.builder()
                .id(90L)
                .gradingResult(grading)
                .criterion(criterion)
                .aiScore(6.0)
                .finalScore(6.0)
                .aiReason("AI reason")
                .finalReason("AI reason")
                .aiEvidence("AI evidence")
                .finalEvidence("AI evidence")
                .aiImprovement("AI improvement")
                .finalImprovement("AI improvement")
                .aiConfidence(0.8)
                .edited(false)
                .build();
    }

    @Test
    void studentSubmissionIsStoredWithoutCallingAi() {
        attempt.setStatus("IN_PROGRESS");
        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(quizRepository.findById(20L)).thenReturn(Optional.of(essay));
        when(attemptRepository.findById(40L)).thenReturn(Optional.of(attempt));
        when(attemptRepository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(answerRepository.save(any())).thenAnswer(call -> {
            QuizAttemptAnswer saved = call.getArgument(0);
            saved.setId(51L);
            return saved;
        });
        when(answerRepository.findByAttempt_Id(40L)).thenReturn(List.of());

        SubmissionView result = service.submit(
                10L,
                20L,
                40L,
                new SubmitRequest(List.of(new AnswerInput(30L, "Student response")))
        );

        assertThat(result.status()).isEqualTo("SUBMITTED");
        assertThat(attempt.getStatus()).isEqualTo("SUBMITTED");
        verify(answerRepository).save(any(QuizAttemptAnswer.class));
        verifyNoInteractions(gradingRepository, criterionGradeRepository);
    }

    @Test
    void teacherCanStartManualGradingWithoutQueueingAi() {
        attempt.setStatus("SUBMITTED");
        EssayRubric rubric = criterionGrade.getCriterion().getRubric();
        EssayRubricCriterion criterion = criterionGrade.getCriterion();
        AtomicReference<EssayGradingResult> savedResult = new AtomicReference<>();
        AtomicReference<EssayCriterionGrade> savedGrade = new AtomicReference<>();

        when(currentUserService.getCurrentUser()).thenReturn(teacher);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(quizRepository.findById(20L)).thenReturn(Optional.of(essay));
        when(attemptRepository.findById(40L)).thenReturn(Optional.of(attempt));
        when(answerRepository.findByAttempt_Id(40L)).thenReturn(List.of(answer));
        when(gradingRepository.findByAnswer_Id(50L))
                .thenAnswer(call -> Optional.ofNullable(savedResult.get()));
        when(rubricRepository.findByQuestion_IdAndActiveTrue(30L))
                .thenReturn(Optional.of(rubric));
        when(criterionRepository.findByRubric_IdOrderByPositionAsc(60L))
                .thenReturn(List.of(criterion));
        when(gradingRepository.save(any())).thenAnswer(call -> {
            EssayGradingResult result = call.getArgument(0);
            result.setId(80L);
            savedResult.set(result);
            return result;
        });
        when(criterionGradeRepository.save(any())).thenAnswer(call -> {
            EssayCriterionGrade grade = call.getArgument(0);
            grade.setId(90L);
            savedGrade.set(grade);
            return grade;
        });
        when(criterionGradeRepository
                .findByGradingResult_IdOrderByCriterion_PositionAsc(80L))
                .thenAnswer(call -> List.of(savedGrade.get()));
        when(attemptRepository.save(any())).thenAnswer(call -> call.getArgument(0));

        SubmissionView result = service.startManualGrading(10L, 20L, 40L);

        assertThat(result.status()).isEqualTo("NEEDS_REVIEW");
        assertThat(attempt.getStatus()).isEqualTo("NEEDS_REVIEW");
        assertThat(savedResult.get().getStatus())
                .isEqualTo(EssayGradingStatus.MANUAL_GRADING);
        assertThat(savedResult.get().getModelName()).isNull();
        assertThat(savedGrade.get().getFinalScore()).isZero();
        assertThat(attempt.getAiQueuedAt()).isNull();
    }

    @Test
    void teacherEditsOnlyFinalFieldsAndKeepsOriginalAiGrade() {
        when(currentUserService.getCurrentUser()).thenReturn(teacher);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(quizRepository.findById(20L)).thenReturn(Optional.of(essay));
        when(attemptRepository.findById(40L)).thenReturn(Optional.of(attempt));
        when(answerRepository.findByAttempt_Id(40L)).thenReturn(List.of(answer));
        when(gradingRepository.findByAnswer_Id(50L)).thenReturn(Optional.of(grading));
        when(criterionGradeRepository
                .findByGradingResult_IdOrderByCriterion_PositionAsc(80L))
                .thenReturn(List.of(criterionGrade));
        when(gradingRepository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(criterionGradeRepository.save(any()))
                .thenAnswer(call -> call.getArgument(0));

        UpdateGradingRequest request = new UpdateGradingRequest(List.of(
                new AnswerGradeEdit(
                        80L,
                        "Teacher overall",
                        List.of(new CriterionEdit(
                                90L,
                                8.0,
                                "Teacher reason",
                                "Teacher evidence",
                                "Teacher improvement",
                                "Clarified this criterion only"
                        )),
                        "Adjusted one rubric criterion"
                )
        ));

        service.updateGrading(10L, 20L, 40L, request);

        assertThat(criterionGrade.getAiScore()).isEqualTo(6.0);
        assertThat(criterionGrade.getAiReason()).isEqualTo("AI reason");
        assertThat(criterionGrade.getAiEvidence()).isEqualTo("AI evidence");
        assertThat(criterionGrade.getFinalScore()).isEqualTo(8.0);
        assertThat(criterionGrade.getFinalReason()).isEqualTo("Teacher reason");
        assertThat(criterionGrade.getEdited()).isTrue();
        assertThat(grading.getAiOverallFeedback()).isEqualTo("AI overall");
        assertThat(grading.getFinalOverallFeedback()).isEqualTo("Teacher overall");
        assertThat(grading.getStatus()).isEqualTo(EssayGradingStatus.TEACHER_EDITED);

        ArgumentCaptor<EssayGradeRevision> revision =
                ArgumentCaptor.forClass(EssayGradeRevision.class);
        verify(revisionRepository).save(revision.capture());
        assertThat(revision.getValue().getSnapshotBefore()).contains("\"score\":6.0");
        assertThat(revision.getValue().getSnapshotAfter()).contains("\"score\":8.0");
        assertThat(revision.getValue().getNote())
                .isEqualTo("Adjusted one rubric criterion");
    }

    @Test
    void teacherCanReopenReleasedGradingAndWithdrawOldMastery() {
        attempt.setStatus("RELEASED");
        attempt.setScore(6);
        attempt.setMaxScore(10);
        attempt.setPercentage(60.0);
        attempt.setPassed(true);
        grading.setStatus(EssayGradingStatus.RELEASED);
        grading.setReleasedAt(LocalDateTime.now().minusHours(1));
        StudentSkillMastery oldMastery = StudentSkillMastery.builder()
                .id(100L)
                .student(student)
                .courseSkill(criterionGrade.getCriterion().getCourseSkill())
                .masteryScore(60.0)
                .assessmentCount(1)
                .correctCount(1)
                .incorrectCount(0)
                .lastAssessedAt(LocalDateTime.now().minusHours(1))
                .build();

        when(currentUserService.getCurrentUser()).thenReturn(teacher);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(quizRepository.findById(20L)).thenReturn(Optional.of(essay));
        when(attemptRepository.findById(40L)).thenReturn(Optional.of(attempt));
        when(answerRepository.findByAttempt_Id(40L)).thenReturn(List.of(answer));
        when(gradingRepository.findByAnswer_Id(50L)).thenReturn(Optional.of(grading));
        when(criterionGradeRepository
                .findByGradingResult_IdOrderByCriterion_PositionAsc(80L))
                .thenReturn(List.of(criterionGrade));
        when(masteryRepository
                .findByStudent_IdAndCourseSkill_Course_IdOrderByMasteryScoreAsc(2L, 10L))
                .thenReturn(List.of(oldMastery));
        when(attemptRepository
                .findByStudent_IdAndQuiz_Course_IdOrderByStartedAtDesc(2L, 10L))
                .thenReturn(List.of(attempt));
        when(gradingRepository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(attemptRepository.save(any())).thenAnswer(call -> call.getArgument(0));

        SubmissionView result = service.reopenGrading(10L, 20L, 40L);

        assertThat(result.status()).isEqualTo("NEEDS_REVIEW");
        assertThat(result.score()).isNull();
        assertThat(result.released()).isFalse();
        assertThat(grading.getStatus()).isEqualTo(EssayGradingStatus.TEACHER_EDITED);
        verify(revisionRepository).save(argThat(revision ->
                revision.getNote().contains("reopened the grading released at")
        ));
        verify(masteryRepository).deleteAll(List.of(oldMastery));
        verify(classificationService).recalculate(eq(student), eq(course), any());
    }
}
