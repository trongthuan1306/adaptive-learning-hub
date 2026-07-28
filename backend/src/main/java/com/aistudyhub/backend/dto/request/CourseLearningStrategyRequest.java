package com.aistudyhub.backend.dto.request;

import com.aistudyhub.backend.enums.QuizDifficulty;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CourseLearningStrategyRequest {

    @NotBlank(message = "Display name cannot be blank")
    @Size(max = 120, message = "Display name must not exceed 120 characters")
    private String displayName;

    @NotBlank(message = "Objective cannot be blank")
    @Size(max = 5000, message = "Objective must not exceed 5000 characters")
    private String objective;

    @NotBlank(message = "Teaching guidance cannot be blank")
    @Size(max = 10000, message = "Teaching guidance must not exceed 10000 characters")
    private String teachingGuidance;

    @NotNull
    @Min(value = 1, message = "Target skill count must be at least 1")
    @Max(value = 20, message = "Target skill count must not exceed 20")
    private Integer targetSkillCount;

    @NotNull
    @Min(value = 1, message = "Activity count must be at least 1")
    @Max(value = 30, message = "Activity count must not exceed 30")
    private Integer activityCount;

    @NotNull(message = "Difficulty is required")
    private QuizDifficulty difficulty;

    @NotNull
    @Min(value = 0, message = "Review ratio cannot be negative")
    @Max(value = 100, message = "Review ratio must not exceed 100")
    private Integer reviewRatio;

    @NotNull
    @Min(value = 0, message = "Challenge ratio cannot be negative")
    @Max(value = 100, message = "Challenge ratio must not exceed 100")
    private Integer challengeRatio;

    @NotNull
    @Min(value = 0, message = "Mastery target cannot be negative")
    @Max(value = 100, message = "Mastery target must not exceed 100")
    private Integer masteryTarget;

    @NotNull
    private Boolean finalQuizEnabled;

    @NotNull
    @Min(value = 0, message = "Final quiz question count cannot be negative")
    @Max(value = 50, message = "Final quiz must not exceed 50 questions")
    private Integer finalQuizQuestionCount;

    @NotNull
    private Boolean finalEssayEnabled;

    @NotNull
    @Min(value = 0, message = "Final essay question count cannot be negative")
    @Max(value = 20, message = "Final essay must not exceed 20 questions")
    private Integer finalEssayQuestionCount;

    @NotNull
    private Boolean active;

    @AssertTrue(message = "Select at least one final assessment and provide a positive question count")
    public boolean isFinalAssessmentConfigurationValid() {
        if (finalQuizEnabled == null || finalEssayEnabled == null
                || finalQuizQuestionCount == null
                || finalEssayQuestionCount == null) {
            return true;
        }
        if (!finalQuizEnabled && !finalEssayEnabled) return false;
        if (finalQuizEnabled && finalQuizQuestionCount < 1) return false;
        return !finalEssayEnabled || finalEssayQuestionCount >= 1;
    }
}
