package com.aistudyhub.backend.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Builder
public class CourseModuleResponse {
    private Long id;
    private Long courseId;
    private String title;
    private String description;
    private Integer position;
    private List<CourseLessonResponse> lessons;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
