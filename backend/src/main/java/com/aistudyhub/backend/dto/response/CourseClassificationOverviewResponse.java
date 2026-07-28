package com.aistudyhub.backend.dto.response;

import com.aistudyhub.backend.enums.StudentClassification;

import java.time.LocalDateTime;
import java.util.List;

public record CourseClassificationOverviewResponse(
        Long courseId,
        long totalStudents,
        List<ClassificationGroup> groups
) {
    public record ClassificationGroup(
            StudentClassification classification,
            String displayName,
            long memberCount,
            List<ClassificationMember> members
    ) {}

    public record ClassificationMember(
            Long studentId,
            String studentName,
            String studentEmail,
            Double overallScore,
            Double masteryAverage,
            Double recentQuizAverage,
            Double lessonCompletionPercentage,
            Integer completedQuizCount,
            Integer assessedSkillCount,
            Integer answeredQuestionCount,
            String reason,
            LocalDateTime classifiedAt
    ) {}
}
