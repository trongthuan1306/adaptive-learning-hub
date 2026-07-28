package com.aistudyhub.backend.dto.response;

import java.time.LocalDateTime;
import java.util.List;

public record StudentCourseProgressResponse(
        Long studentId,
        String studentName,
        String studentEmail,
        LocalDateTime enrolledAt,
        long totalLessons,
        long completedLessons,
        int lessonCompletionPercentage,
        long completedQuizCount,
        Double averageQuizScore,
        String currentClassification,
        Double classificationScore,
        Double classificationMasteryAverage,
        Double classificationRecentQuizAverage,
        Double classificationLessonCompletion,
        Integer assessedSkillCount,
        Integer answeredQuestionCount,
        String classificationReason,
        LocalDateTime classificationUpdatedAt,
        List<LessonItem> lessons,
        List<QuizItem> quizAttempts,
        List<SkillItem> skills,
        List<ClassificationHistoryItem> classificationHistory
) {
    public record LessonItem(
            Long lessonId,
            String moduleTitle,
            String lessonTitle,
            boolean completed,
            LocalDateTime completedAt
    ) {}

    public record QuizItem(
            Long attemptId,
            Long quizId,
            String quizTitle,
            double percentage,
            boolean passed,
            int durationSeconds,
            LocalDateTime submittedAt
    ) {}

    public record SkillItem(
            Long skillId,
            String skillName,
            double masteryScore,
            int assessmentCount,
            int correctCount,
            int incorrectCount,
            String level,
            LocalDateTime lastAssessedAt
    ) {}

    public record ClassificationHistoryItem(
            Long id,
            String previousClassification,
            String currentClassification,
            double overallScore,
            double masteryAverage,
            double recentQuizAverage,
            double lessonCompletionPercentage,
            String reason,
            LocalDateTime changedAt
    ) {}
}
