package com.aistudyhub.backend.learning;

import com.aistudyhub.backend.entity.*;
import com.aistudyhub.backend.enums.*;
import com.aistudyhub.backend.repository.*;
import com.aistudyhub.backend.service.EssayGradingQueueProcessor;
import com.aistudyhub.backend.service.PromptInjectionDetector;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EssayGradingQueueProcessorTest {
    @Mock QuizAttemptRepository attemptRepository;
    @Mock QuizAttemptAnswerRepository answerRepository;
    @Mock EssayRubricRepository rubricRepository;
    @Mock EssayRubricCriterionRepository criterionRepository;
    @Mock EssayGradingResultRepository gradingRepository;
    @Mock EssayCriterionGradeRepository criterionGradeRepository;

    private EssayGradingQueueProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new EssayGradingQueueProcessor(
                attemptRepository,
                answerRepository,
                rubricRepository,
                criterionRepository,
                gradingRepository,
                criterionGradeRepository,
                new ObjectMapper(),
                new PromptInjectionDetector()
        );
    }

    @Test
    void oneQueueJobBuildsOneRequestContainingEveryStudentAnswer() {
        User teacher = User.builder().id(1L).role(UserRole.TEACHER).build();
        User student = User.builder().id(2L).role(UserRole.USER).build();
        Course course = Course.builder().id(10L).teacher(teacher).build();
        CourseSkill skill = CourseSkill.builder()
                .id(11L)
                .course(course)
                .name("Reasoning")
                .status(CourseSkillStatus.ACTIVE)
                .build();
        Quiz essay = Quiz.builder()
                .id(20L)
                .course(course)
                .user(teacher)
                .title("Complete essay")
                .quizType(QuizType.ESSAY)
                .difficulty(QuizDifficulty.MEDIUM)
                .build();
        QuizQuestion firstQuestion = question(31L, essay, skill, "Question 1");
        QuizQuestion secondQuestion = question(32L, essay, skill, "Question 2");
        QuizAttempt attempt = QuizAttempt.builder()
                .id(40L)
                .quiz(essay)
                .student(student)
                .status("AI_GRADING")
                .build();
        QuizAttemptAnswer firstAnswer = QuizAttemptAnswer.builder()
                .id(51L)
                .attempt(attempt)
                .question(firstQuestion)
                .answerText("Student answer 1")
                .build();
        QuizAttemptAnswer secondAnswer = QuizAttemptAnswer.builder()
                .id(52L)
                .attempt(attempt)
                .question(secondQuestion)
                .answerText("Student answer 2")
                .build();
        EssayRubric firstRubric = rubric(61L, firstQuestion);
        EssayRubric secondRubric = rubric(62L, secondQuestion);
        EssayRubricCriterion firstCriterion = criterion(71L, firstRubric, skill);
        EssayRubricCriterion secondCriterion = criterion(72L, secondRubric, skill);

        when(attemptRepository.findById(40L)).thenReturn(Optional.of(attempt));
        when(answerRepository.findByAttempt_Id(40L))
                .thenReturn(List.of(firstAnswer, secondAnswer));
        when(rubricRepository.findByQuestion_IdAndActiveTrue(31L))
                .thenReturn(Optional.of(firstRubric));
        when(rubricRepository.findByQuestion_IdAndActiveTrue(32L))
                .thenReturn(Optional.of(secondRubric));
        when(criterionRepository.findByRubric_IdOrderByPositionAsc(61L))
                .thenReturn(List.of(firstCriterion));
        when(criterionRepository.findByRubric_IdOrderByPositionAsc(62L))
                .thenReturn(List.of(secondCriterion));

        var request = processor.buildRequest(40L);

        assertThat(request.essayTitle()).isEqualTo("Complete essay");
        assertThat(request.questions()).hasSize(2);
        assertThat(request.questions())
                .extracting(item -> item.questionId())
                .containsExactly(31L, 32L);
        assertThat(request.questions())
                .extracting(item -> item.studentAnswer())
                .containsExactly("Student answer 1", "Student answer 2");
        assertThat(request.questions())
                .allMatch(item -> !item.promptInjectionDetected());
    }

    private QuizQuestion question(
            Long id,
            Quiz essay,
            CourseSkill skill,
            String text
    ) {
        return QuizQuestion.builder()
                .id(id)
                .quiz(essay)
                .questionText(text)
                .referenceAnswer("Reference " + id)
                .courseSkill(skill)
                .points(10)
                .build();
    }

    private EssayRubric rubric(Long id, QuizQuestion question) {
        return EssayRubric.builder()
                .id(id)
                .question(question)
                .version(1)
                .totalPoints(10)
                .active(true)
                .build();
    }

    private EssayRubricCriterion criterion(
            Long id,
            EssayRubric rubric,
            CourseSkill skill
    ) {
        return EssayRubricCriterion.builder()
                .id(id)
                .rubric(rubric)
                .courseSkill(skill)
                .name("Criterion " + id)
                .description("Description")
                .maxPoints(10)
                .position(1)
                .build();
    }
}
