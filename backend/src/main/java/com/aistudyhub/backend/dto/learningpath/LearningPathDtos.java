package com.aistudyhub.backend.dto.learningpath;

import com.aistudyhub.backend.enums.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.LocalDateTime;
import java.util.List;

public final class LearningPathDtos {
    private LearningPathDtos() {}

    public record GenerateRequest(
            @NotNull Long studentId,
            @NotNull LearningPathScopeType scopeType,
            Long scopeId,
            @Future LocalDateTime dueAt,
            Boolean autoRegenerate,
            @Min(1) @Max(365) Integer regenerationIntervalDays
    ) {
        @AssertTrue(message = "Auto regeneration requires a deadline and an interval from 1 to 365 days")
        public boolean isRegenerationConfigurationValid() {
            if (!Boolean.TRUE.equals(autoRegenerate)) return true;
            return dueAt != null
                    && regenerationIntervalDays != null
                    && regenerationIntervalDays >= 1
                    && regenerationIntervalDays <= 365;
        }
    }

    public record ActivityInput(
            @NotNull LearningPathActivityType type,
            @NotBlank @Size(max = 255) String title,
            @NotBlank @Size(max = 10000) String objective,
            @NotBlank @Size(max = 30000) String instructions,
            @NotBlank @Size(max = 10000) String completionCriteria,
            @NotEmpty List<@NotNull Long> skillIds,
            @NotEmpty List<@NotNull Long> sourceChunkIds
    ) {}

    public record UpdateRequest(
            @NotBlank @Size(max = 255) String title,
            @NotBlank @Size(max = 20000) String rationale,
            @NotNull @Min(0) @Max(100) Integer targetMastery,
            @Future LocalDateTime dueAt,
            Boolean autoRegenerate,
            @Min(1) @Max(365) Integer regenerationIntervalDays,
            @NotEmpty @Size(max = 30) List<@Valid ActivityInput> activities
    ) {
        @AssertTrue(message = "Auto regeneration requires a deadline and an interval from 1 to 365 days")
        public boolean isRegenerationConfigurationValid() {
            if (!Boolean.TRUE.equals(autoRegenerate)) return true;
            return dueAt != null
                    && regenerationIntervalDays != null
                    && regenerationIntervalDays >= 1
                    && regenerationIntervalDays <= 365;
        }
    }

    public record TargetSkillView(
            Long skillId,
            String skillName,
            Double currentMastery,
            Double targetMastery,
            String reason
    ) {}

    public record SourceChunkView(
            Long chunkId,
            Long documentId,
            String documentTitle,
            Integer chunkIndex
    ) {}

    public record ActivityView(
            Long id,
            Integer position,
            LearningPathActivityType type,
            String title,
            String objective,
            String instructions,
            String completionCriteria,
            Boolean completed,
            LocalDateTime completedAt,
            List<Long> skillIds,
            List<String> skillNames,
            List<SourceChunkView> sources
    ) {}

    public record AssessmentView(
            Long assessmentId,
            QuizType type,
            String title,
            String status,
            Integer questionCount,
            Long attemptId,
            String attemptStatus,
            Double percentage,
            Boolean passed,
            Boolean editable,
            Boolean canReset
    ) {}

    public record PathView(
            Long id,
            Long courseId,
            Long studentId,
            String studentName,
            StudentClassification classification,
            LearningPathScopeType scopeType,
            Long scopeId,
            String scopeTitle,
            LearningPathStatus status,
            String title,
            String rationale,
            Integer targetMastery,
            Integer reviewRatio,
            Integer standardRatio,
            Integer challengeRatio,
            QuizDifficulty difficulty,
            Boolean finalQuizEnabled,
            Integer finalQuizQuestionCount,
            Boolean finalEssayEnabled,
            Integer finalEssayQuestionCount,
            Integer completedActivities,
            Integer totalActivities,
            LocalDateTime dueAt,
            Boolean autoRegenerate,
            Integer regenerationIntervalDays,
            Long previousPathId,
            LocalDateTime nextPathGeneratedAt,
            String regenerationError,
            LocalDateTime publishedAt,
            LocalDateTime completedAt,
            LocalDateTime generatedAt,
            LocalDateTime createdAt,
            LocalDateTime updatedAt,
            List<TargetSkillView> targetSkills,
            List<ActivityView> activities,
            List<AssessmentView> assessments
    ) {}
}
