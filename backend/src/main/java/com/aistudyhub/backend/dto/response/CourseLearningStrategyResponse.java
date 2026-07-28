package com.aistudyhub.backend.dto.response;

import com.aistudyhub.backend.enums.QuizDifficulty;
import com.aistudyhub.backend.enums.StudentClassification;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class CourseLearningStrategyResponse {
    private Long id;
    private Long courseId;
    private StudentClassification classification;
    private String displayName;
    private String objective;
    private String teachingGuidance;
    private Integer targetSkillCount;
    private Integer activityCount;
    private QuizDifficulty difficulty;
    private Integer reviewRatio;
    private Integer challengeRatio;
    private Integer masteryTarget;
    private Boolean finalQuizEnabled;
    private Integer finalQuizQuestionCount;
    private Boolean finalEssayEnabled;
    private Integer finalEssayQuestionCount;
    private Boolean active;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
