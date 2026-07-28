package com.aistudyhub.backend.dto.courseessay;

import com.aistudyhub.backend.enums.EssayGradingStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.LocalDateTime;
import java.util.List;

public final class CourseEssayDtos {
    private CourseEssayDtos() {}

    public record CriterionInput(
            @NotBlank @Size(max = 255) String name,
            @NotBlank @Size(max = 5000) String description,
            @NotNull Long skillId,
            @NotNull @Min(1) @Max(100) Integer maxPoints
    ) {}

    public record QuestionInput(
            @NotBlank @Size(max = 10000) String text,
            @NotBlank @Size(max = 20000) String referenceAnswer,
            @NotEmpty List<@Valid CriterionInput> criteria
    ) {}

    public record CreateRequest(
            @NotBlank @Size(max = 255) String title,
            @NotNull @Min(1) @Max(480) Integer durationMinutes,
            @NotNull @Min(0) @Max(100) Integer passingScore,
            @NotNull Boolean reviewEnabled,
            Long assignedStudentId,
            Long learningPathId,
            @NotEmpty List<@Valid QuestionInput> questions
    ) {}

    public record UpdateRequest(
            @NotBlank @Size(max = 255) String title,
            @NotNull @Min(1) @Max(480) Integer durationMinutes,
            @NotNull @Min(0) @Max(100) Integer passingScore,
            @NotNull Boolean reviewEnabled,
            @NotEmpty List<@Valid QuestionInput> questions
    ) {}

    public record AiCriterionDraft(
            @Size(max = 255) String name,
            @Size(max = 5000) String description,
            Long skillId,
            @Min(1) @Max(100) Integer maxPoints
    ) {}

    public record AiQuestionDraft(
            @Size(max = 10000) String text,
            @Size(max = 20000) String referenceAnswer,
            List<@Valid AiCriterionDraft> criteria
    ) {}

    public record AiDraftRequest(
            @NotBlank String scopeType,
            Long scopeId,
            @NotBlank String mode,
            @NotNull @Min(1) @Max(20) Integer questionCount,
            @NotBlank String difficulty,
            @Size(max = 255) String title,
            List<@Valid AiQuestionDraft> questions
    ) {}

    public record AiDraftResponse(
            String title,
            List<QuestionInput> questions
    ) {}

    public record CriterionView(
            Long id,
            String name,
            String description,
            Long skillId,
            String skillName,
            Integer maxPoints,
            Integer position
    ) {}

    public record QuestionView(
            Long id,
            String text,
            String referenceAnswer,
            Integer points,
            List<CriterionView> criteria
    ) {}

    public record EssayView(
            Long id,
            String title,
            String status,
            Integer durationMinutes,
            Integer passingScore,
            Boolean reviewEnabled,
            Integer questionCount,
            Long assignedStudentId,
            String assignedStudentName,
            Long learningPathId,
            LocalDateTime createdAt,
            List<QuestionView> questions
    ) {}

    public record StartResponse(
            Long attemptId,
            LocalDateTime startedAt,
            LocalDateTime expiresAt,
            EssayView essay
    ) {}

    public record AnswerInput(
            @NotNull Long questionId,
            @NotBlank @Size(max = 50000) String text
    ) {}

    public record SubmitRequest(@NotEmpty List<@Valid AnswerInput> answers) {}

    public record AiQueueRequest(
            @NotEmpty @Size(max = 200) List<@NotNull Long> attemptIds
    ) {}

    public record AiQueueItem(
            Long attemptId,
            String status,
            String reason
    ) {}

    public record AiQueueResponse(
            Integer accepted,
            Integer skipped,
            List<AiQueueItem> attempts
    ) {}

    public record RosterItemView(
            Long studentId,
            String studentName,
            String studentEmail,
            Long attemptId,
            String status,
            LocalDateTime startedAt,
            LocalDateTime submittedAt,
            Integer durationSeconds,
            Integer score,
            Integer maxScore,
            Double percentage,
            Boolean passed,
            Integer aiRetryCount,
            LocalDateTime aiQueuedAt,
            LocalDateTime aiStartedAt,
            LocalDateTime aiFinishedAt,
            String aiError,
            Boolean canQueue
    ) {}

    public record CriterionGradeView(
            Long id,
            Long criterionId,
            String criterionName,
            String criterionDescription,
            Long skillId,
            String skillName,
            Integer maxPoints,
            Double aiScore,
            Double finalScore,
            String aiReason,
            String finalReason,
            String aiEvidence,
            String finalEvidence,
            String aiImprovement,
            String finalImprovement,
            Double aiConfidence,
            String teacherNote,
            Boolean edited
    ) {}

    public record GradingView(
            Long id,
            EssayGradingStatus status,
            Double aiTotalScore,
            Double finalTotalScore,
            String aiOverallFeedback,
            String finalOverallFeedback,
            Double aiConfidence,
            String modelName,
            String errorMessage,
            Boolean promptInjectionDetected,
            String promptInjectionRiskLevel,
            List<String> promptInjectionSignals,
            LocalDateTime gradedAt,
            LocalDateTime reviewedAt,
            LocalDateTime releasedAt,
            List<CriterionGradeView> criteria
    ) {}

    public record AnswerView(
            Long answerId,
            Long questionId,
            String questionText,
            String referenceAnswer,
            String answerText,
            Integer maxPoints,
            GradingView grading
    ) {}

    public record SubmissionView(
            Long attemptId,
            Long essayId,
            String essayTitle,
            Long studentId,
            String studentName,
            String status,
            Integer score,
            Integer maxScore,
            Double percentage,
            Boolean passed,
            Integer durationSeconds,
            LocalDateTime startedAt,
            LocalDateTime submittedAt,
            Integer aiRetryCount,
            LocalDateTime aiQueuedAt,
            LocalDateTime aiStartedAt,
            LocalDateTime aiFinishedAt,
            String aiError,
            Boolean released,
            Boolean reviewAllowed,
            List<AnswerView> answers
    ) {}

    public record CriterionEdit(
            @NotNull Long criterionGradeId,
            @NotNull @DecimalMin("0.0") Double finalScore,
            @NotBlank @Size(max = 10000) String finalReason,
            @Size(max = 10000) String finalEvidence,
            @Size(max = 10000) String finalImprovement,
            @Size(max = 5000) String teacherNote
    ) {}

    public record AnswerGradeEdit(
            @NotNull Long gradingResultId,
            @NotBlank @Size(max = 20000) String finalOverallFeedback,
            @NotEmpty List<@Valid CriterionEdit> criteria,
            @Size(max = 5000) String revisionNote
    ) {}

    public record UpdateGradingRequest(
            @NotEmpty List<@Valid AnswerGradeEdit> answers
    ) {}
}
