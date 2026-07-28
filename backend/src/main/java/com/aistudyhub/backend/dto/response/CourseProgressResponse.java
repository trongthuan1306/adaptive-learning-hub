package com.aistudyhub.backend.dto.response;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class CourseProgressResponse {
    private Long courseId;
    private long totalPublishedLessons;
    private long completedLessons;
    private int completionPercentage;
}
