package com.aistudyhub.backend.dto.python;

import java.util.List;

public final class EssayAiDtos {
    private EssayAiDtos() {}

    public record CriterionRequest(
            Long criterionId,
            String name,
            String description,
            String skillName,
            Double maxPoints
    ) {}

    public record QuestionRequest(
            Long questionId,
            String question,
            String referenceAnswer,
            String studentAnswer,
            Boolean promptInjectionDetected,
            String promptInjectionRiskLevel,
            List<String> promptInjectionSignals,
            List<CriterionRequest> criteria
    ) {}

    public record GradeRequest(
            String essayTitle,
            List<QuestionRequest> questions
    ) {}

    public record CriterionGrade(
            Long criterionId,
            Double score,
            String reason,
            String evidence,
            String improvement,
            Double confidence
    ) {}

    public record QuestionGrade(
            Long questionId,
            String overallFeedback,
            Double confidence,
            List<CriterionGrade> criteria
    ) {}

    public record GradeResponse(
            String overallFeedback,
            Double confidence,
            String modelName,
            List<QuestionGrade> questionGradings
    ) {}

    public record GenerationSkill(
            Long skillId,
            String name,
            String description
    ) {}

    public record GenerationCriterionDraft(
            String name,
            String description,
            Long skillId,
            Integer maxPoints
    ) {}

    public record GenerationQuestionDraft(
            String text,
            String referenceAnswer,
            List<GenerationCriterionDraft> criteria
    ) {}

    public record GenerationChunk(
            Integer chunkIndex,
            String chunkText,
            Integer textLength
    ) {}

    public record GenerationRequest(
            String courseTitle,
            String scopeLabel,
            String mode,
            String difficulty,
            Integer questionCount,
            String title,
            List<GenerationSkill> skills,
            List<GenerationQuestionDraft> teacherQuestions,
            List<GenerationChunk> chunks
    ) {}

    public record GeneratedCriterion(
            String name,
            String description,
            Long skillId,
            Integer maxPoints
    ) {}

    public record GeneratedQuestion(
            String text,
            String referenceAnswer,
            List<GeneratedCriterion> criteria
    ) {}

    public record GenerationResponse(
            String title,
            List<GeneratedQuestion> questions,
            String modelName,
            PythonTokenUsage usage
    ) {}
}
