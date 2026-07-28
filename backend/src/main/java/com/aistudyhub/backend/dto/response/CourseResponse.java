package com.aistudyhub.backend.dto.response;

import com.aistudyhub.backend.enums.CourseStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class CourseResponse {
    private Long id;
    private String title;
    private String description;
    private CourseStatus status;
    private Long teacherId;
    private String teacherName;
    private long learnerCount;
    private boolean requiresPassword;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
