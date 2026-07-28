package com.aistudyhub.backend.dto.coursequiz;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.List;

public final class CourseQuizDtos {
    private CourseQuizDtos() {}

    public record OptionInput(@NotBlank @Size(max = 2000) String text, boolean correct) {}
    public record QuestionInput(
            @NotBlank @Size(max = 5000) String text,
            @Size(max = 5000) String explanation,
            @NotNull Long skillId,
            @Min(1) @Max(100) Integer points,
            @NotNull @Size(min = 4, max = 4) List<@Valid OptionInput> options) {}
    public record CreateRequest(
            @NotBlank @Size(max = 255) String title,
            @Min(1) @Max(480) Integer durationMinutes,
            @Min(0) @Max(100) Integer passingScore,
            Long assignedStudentId,
            Long learningPathId,
            @NotEmpty List<@Valid QuestionInput> questions) {}
    public record AiCreateRequest(
            @NotBlank String scopeType,
            Long scopeId,
            @Min(1) @Max(20) Integer questionCount,
            String difficulty,
            Long assignedStudentId,
            Long learningPathId) {}
    public record UpdateRequest(
            @NotBlank @Size(max = 255) String title,
            @Min(1) @Max(480) Integer durationMinutes,
            @Min(0) @Max(100) Integer passingScore,
            @NotEmpty List<@Valid QuestionInput> questions) {}
    public record AnswerInput(@NotNull Long questionId, Long optionId) {}
    public record SubmitRequest(@NotEmpty List<@Valid AnswerInput> answers) {}
    public record OptionView(Long id, String text, Boolean correct) {}
    public record QuestionView(Long id, String text, String explanation, Long skillId,
                               String skillName, Integer points, List<OptionView> options) {}
    public record QuizView(Long id, Long courseId, String title, String status,
                           Integer durationMinutes, Integer passingScore, Boolean reviewEnabled,
                           Integer questionCount, Boolean attemptUsed,
                           Long assignedStudentId, String assignedStudentName,
                           Long learningPathId,
                           LocalDateTime createdAt, List<QuestionView> questions) {}
    public record StartResponse(Long attemptId, LocalDateTime startedAt, LocalDateTime expiresAt,
                                QuizView quiz) {}
    public record SkillResult(Long skillId, String skillName, int correct, int total,
                              double score, String classification) {}
    public record AnswerReview(Long questionId, String questionText, Long selectedOptionId,
                               String selectedOptionText, Long correctOptionId,
                               String correctOptionText, boolean correct,
                               String explanation, String skillName) {}
    public record AttemptResult(Long attemptId, Long quizId, Long studentId, String studentName,
                                int score, int maxScore, double percentage, boolean passed,
                                int durationSeconds, LocalDateTime submittedAt,
                                boolean reviewAllowed, List<SkillResult> skills,
                                List<AnswerReview> answerReviews) {}
    public record AttemptStatusView(
            Long studentId,
            String studentName,
            String studentEmail,
            Long attemptId,
            String status,
            Double percentage,
            LocalDateTime startedAt,
            LocalDateTime submittedAt,
            Boolean canReset
    ) {}
}
