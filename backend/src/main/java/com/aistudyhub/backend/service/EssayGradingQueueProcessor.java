package com.aistudyhub.backend.service;

import com.aistudyhub.backend.dto.python.EssayAiDtos.*;
import com.aistudyhub.backend.entity.*;
import com.aistudyhub.backend.enums.*;
import com.aistudyhub.backend.repository.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class EssayGradingQueueProcessor {
    private static final int MAX_RETRIES = 3;
    private static final int[] RETRY_DELAYS_SECONDS = {5, 15, 45};

    private final QuizAttemptRepository attemptRepository;
    private final QuizAttemptAnswerRepository answerRepository;
    private final EssayRubricRepository rubricRepository;
    private final EssayRubricCriterionRepository criterionRepository;
    private final EssayGradingResultRepository gradingRepository;
    private final EssayCriterionGradeRepository criterionGradeRepository;
    private final ObjectMapper objectMapper;
    private final PromptInjectionDetector promptInjectionDetector;

    @Transactional
    public Optional<Long> claimNext() {
        LocalDateTime now = LocalDateTime.now();
        return attemptRepository
                .findFirstByStatusAndQuiz_QuizTypeAndValidTrueAndAiQueuedAtLessThanEqualOrderByAiQueuedAtAsc(
                        "AI_QUEUED",
                        QuizType.ESSAY,
                        now
                )
                .map(attempt -> {
                    attempt.setStatus("AI_GRADING");
                    attempt.setAiStartedAt(now);
                    attempt.setAiError(null);
                    attemptRepository.save(attempt);
                    return attempt.getId();
                });
    }

    @Transactional(readOnly = true)
    public GradeRequest buildRequest(Long attemptId) {
        QuizAttempt attempt = essayAttempt(attemptId);
        if (!"AI_GRADING".equals(attempt.getStatus())) {
            throw new IllegalStateException("Essay attempt is not claimed for AI grading");
        }
        List<QuestionRequest> questions = answerRepository.findByAttempt_Id(attemptId)
                .stream()
                .map(answer -> {
                    PromptInjectionDetector.Detection detection =
                            promptInjectionDetector.inspect(answer.getAnswerText());
                    QuizQuestion question = answer.getQuestion();
                    EssayRubric rubric = rubricRepository
                            .findByQuestion_IdAndActiveTrue(question.getId())
                            .orElseThrow(() -> new IllegalStateException(
                                    "Essay rubric not found for question " + question.getId()
                            ));
                    List<CriterionRequest> criteria = criterionRepository
                            .findByRubric_IdOrderByPositionAsc(rubric.getId())
                            .stream()
                            .map(criterion -> new CriterionRequest(
                                    criterion.getId(),
                                    criterion.getName(),
                                    criterion.getDescription(),
                                    criterion.getCourseSkill().getName(),
                                    criterion.getMaxPoints().doubleValue()
                            ))
                            .toList();
                    return new QuestionRequest(
                            question.getId(),
                            question.getQuestionText(),
                            question.getReferenceAnswer(),
                            answer.getAnswerText(),
                            detection.detected(),
                            detection.riskLevel(),
                            detection.signalCodes(),
                            criteria
                    );
                })
                .toList();
        if (questions.isEmpty()) {
            throw new IllegalStateException("Essay submission has no answers");
        }
        return new GradeRequest(attempt.getQuiz().getTitle(), questions);
    }

    @Transactional
    public void saveSuccess(Long attemptId, GradeResponse response) {
        QuizAttempt attempt = essayAttempt(attemptId);
        if (!"AI_GRADING".equals(attempt.getStatus())) {
            throw new IllegalStateException("Essay attempt is no longer being graded");
        }
        if (response == null || response.questionGradings() == null) {
            throw new IllegalStateException("AI returned no question gradings");
        }
        List<QuizAttemptAnswer> answers = answerRepository.findByAttempt_Id(attemptId);
        Map<Long, QuestionGrade> byQuestion = uniqueMap(
                response.questionGradings(),
                QuestionGrade::questionId,
                "AI returned duplicate question grading"
        );
        Set<Long> expectedQuestionIds = answers.stream()
                .map(answer -> answer.getQuestion().getId())
                .collect(Collectors.toSet());
        if (!byQuestion.keySet().equals(expectedQuestionIds)) {
            throw new IllegalStateException(
                    "AI response does not match every question in the submission"
            );
        }

        record Validated(
                QuizAttemptAnswer answer,
                QuestionGrade questionGrade,
                List<EssayRubricCriterion> criteria,
                Map<Long, CriterionGrade> grades
        ) {}
        List<Validated> validated = new ArrayList<>();
        for (QuizAttemptAnswer answer : answers) {
            QuestionGrade questionGrade = byQuestion.get(answer.getQuestion().getId());
            EssayRubric rubric = rubricRepository
                    .findByQuestion_IdAndActiveTrue(answer.getQuestion().getId())
                    .orElseThrow(() -> new IllegalStateException("Essay rubric not found"));
            List<EssayRubricCriterion> criteria =
                    criterionRepository.findByRubric_IdOrderByPositionAsc(rubric.getId());
            Map<Long, CriterionGrade> grades = uniqueMap(
                    questionGrade.criteria(),
                    CriterionGrade::criterionId,
                    "AI returned duplicate rubric criterion"
            );
            Set<Long> expectedCriteria = criteria.stream()
                    .map(EssayRubricCriterion::getId)
                    .collect(Collectors.toSet());
            if (!grades.keySet().equals(expectedCriteria)) {
                throw new IllegalStateException(
                        "AI response does not match every rubric criterion"
                );
            }
            for (EssayRubricCriterion criterion : criteria) {
                Double score = grades.get(criterion.getId()).score();
                if (score == null || score < 0 || score > criterion.getMaxPoints()) {
                    throw new IllegalStateException(
                            "AI returned an invalid score for criterion " + criterion.getId()
                    );
                }
            }
            validated.add(new Validated(answer, questionGrade, criteria, grades));
        }

        LocalDateTime now = LocalDateTime.now();
        for (Validated item : validated) {
            EssayGradingResult result = gradingRepository
                    .findByAnswer_Id(item.answer().getId())
                    .orElseGet(() -> EssayGradingResult.builder()
                            .answer(item.answer())
                            .build());
            if (result.getId() != null) {
                criterionGradeRepository.deleteByGradingResult_Id(result.getId());
            }
            double total = item.criteria().stream()
                    .mapToDouble(criterion -> item.grades()
                            .get(criterion.getId()).score())
                    .sum();
            result.setStatus(EssayGradingStatus.AI_GRADED);
            result.setAiTotalScore(total);
            result.setFinalTotalScore(total);
            result.setAiOverallFeedback(nonBlank(
                    item.questionGrade().overallFeedback(),
                    "AI did not provide feedback for this question."
            ));
            result.setFinalOverallFeedback(result.getAiOverallFeedback());
            result.setAiConfidence(clampConfidence(item.questionGrade().confidence()));
            result.setModelName(response.modelName());
            result.setPromptVersion("essay-submission-v3");
            PromptInjectionDetector.Detection detection =
                    promptInjectionDetector.inspect(item.answer().getAnswerText());
            result.setPromptInjectionDetected(detection.detected());
            result.setPromptInjectionRiskLevel(detection.riskLevel());
            result.setPromptInjectionSignals(json(detection.signalCodes()));
            result.setRawAiResponse(json(item.questionGrade()));
            result.setErrorMessage(null);
            result.setGradedAt(now);
            result.setReviewedBy(null);
            result.setReviewedAt(null);
            result.setReleasedAt(null);
            result = gradingRepository.save(result);

            for (EssayRubricCriterion criterion : item.criteria()) {
                CriterionGrade ai = item.grades().get(criterion.getId());
                criterionGradeRepository.save(EssayCriterionGrade.builder()
                        .gradingResult(result)
                        .criterion(criterion)
                        .aiScore(ai.score())
                        .finalScore(ai.score())
                        .aiReason(nonBlank(ai.reason(), "AI did not provide a reason."))
                        .finalReason(nonBlank(ai.reason(), "AI did not provide a reason."))
                        .aiEvidence(clean(ai.evidence()))
                        .finalEvidence(clean(ai.evidence()))
                        .aiImprovement(clean(ai.improvement()))
                        .finalImprovement(clean(ai.improvement()))
                        .aiConfidence(clampConfidence(ai.confidence()))
                        .edited(false)
                        .build());
            }
        }
        attempt.setStatus("NEEDS_REVIEW");
        attempt.setAiFinishedAt(now);
        attempt.setAiError(null);
        attemptRepository.save(attempt);
    }

    @Transactional
    public void markFailure(Long attemptId, String message) {
        QuizAttempt attempt = essayAttempt(attemptId);
        int retries = Optional.ofNullable(attempt.getAiRetryCount()).orElse(0) + 1;
        attempt.setAiRetryCount(retries);
        attempt.setAiError(limit(message, 10000));
        attempt.setAiStartedAt(null);
        if (retries < MAX_RETRIES) {
            attempt.setStatus("AI_QUEUED");
            attempt.setAiQueuedAt(LocalDateTime.now().plusSeconds(
                    RETRY_DELAYS_SECONDS[retries - 1]
            ));
        } else {
            attempt.setStatus("AI_FAILED");
            attempt.setAiFinishedAt(LocalDateTime.now());
            createManualFallback(attempt);
        }
        attemptRepository.save(attempt);
    }

    @Transactional
    public int recoverStaleJobs(LocalDateTime cutoff) {
        List<QuizAttempt> stale = attemptRepository
                .findByStatusAndQuiz_QuizTypeAndAiStartedAtBefore(
                        "AI_GRADING",
                        QuizType.ESSAY,
                        cutoff
                ).stream()
                .filter(attempt -> Boolean.TRUE.equals(attempt.getValid()))
                .toList();
        LocalDateTime now = LocalDateTime.now();
        stale.forEach(attempt -> {
            attempt.setStatus("AI_QUEUED");
            attempt.setAiQueuedAt(now);
            attempt.setAiStartedAt(null);
            attempt.setAiError("Recovered after an interrupted AI grading worker.");
            attemptRepository.save(attempt);
        });
        if (!stale.isEmpty()) {
            log.warn("Recovered {} stale essay AI grading jobs", stale.size());
        }
        return stale.size();
    }

    private void createManualFallback(QuizAttempt attempt) {
        for (QuizAttemptAnswer answer : answerRepository.findByAttempt_Id(attempt.getId())) {
            QuizQuestion question = answer.getQuestion();
            EssayRubric rubric = rubricRepository
                    .findByQuestion_IdAndActiveTrue(question.getId())
                    .orElseThrow(() -> new IllegalStateException("Essay rubric not found"));
            List<EssayRubricCriterion> criteria =
                    criterionRepository.findByRubric_IdOrderByPositionAsc(rubric.getId());
            EssayGradingResult result = gradingRepository.findByAnswer_Id(answer.getId())
                    .orElseGet(() -> EssayGradingResult.builder().answer(answer).build());
            if (result.getId() != null) {
                criterionGradeRepository.deleteByGradingResult_Id(result.getId());
            }
            result.setStatus(EssayGradingStatus.AI_FAILED);
            result.setAiTotalScore(0.0);
            result.setFinalTotalScore(0.0);
            result.setAiOverallFeedback("AI grading failed after all retries.");
            result.setFinalOverallFeedback("Teacher must review this answer manually.");
            result.setAiConfidence(0.0);
            result.setPromptVersion("essay-submission-v3");
            PromptInjectionDetector.Detection detection =
                    promptInjectionDetector.inspect(answer.getAnswerText());
            result.setPromptInjectionDetected(detection.detected());
            result.setPromptInjectionRiskLevel(detection.riskLevel());
            result.setPromptInjectionSignals(json(detection.signalCodes()));
            result.setErrorMessage(attempt.getAiError());
            result.setGradedAt(LocalDateTime.now());
            result = gradingRepository.save(result);
            for (EssayRubricCriterion criterion : criteria) {
                criterionGradeRepository.save(EssayCriterionGrade.builder()
                        .gradingResult(result)
                        .criterion(criterion)
                        .aiScore(0.0)
                        .finalScore(0.0)
                        .aiReason("AI grading failed.")
                        .finalReason("Teacher review is required.")
                        .aiConfidence(0.0)
                        .edited(false)
                        .build());
            }
        }
    }

    private QuizAttempt essayAttempt(Long attemptId) {
        QuizAttempt attempt = attemptRepository.findById(attemptId)
                .orElseThrow(() -> new IllegalStateException("Essay attempt not found"));
        if (attempt.getQuiz().getQuizType() != QuizType.ESSAY) {
            throw new IllegalStateException("Attempt is not an essay submission");
        }
        return attempt;
    }

    private <T> Map<Long, T> uniqueMap(
            List<T> values,
            Function<T, Long> id,
            String duplicateMessage
    ) {
        if (values == null) throw new IllegalStateException("AI returned an incomplete response");
        try {
            return values.stream().collect(Collectors.toMap(id, Function.identity()));
        } catch (IllegalStateException duplicate) {
            throw new IllegalStateException(duplicateMessage);
        }
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("Unable to store raw AI grading response", error);
        }
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String nonBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static double clampConfidence(Double value) {
        return value == null ? 0 : Math.max(0, Math.min(value, 1));
    }

    private static String limit(String value, int max) {
        if (value == null) return "Unknown AI grading error";
        return value.length() <= max ? value : value.substring(0, max);
    }
}
