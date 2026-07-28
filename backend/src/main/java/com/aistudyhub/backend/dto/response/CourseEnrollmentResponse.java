package com.aistudyhub.backend.dto.response;

import com.aistudyhub.backend.enums.EnrollmentStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class CourseEnrollmentResponse {
    private Long id;
    private Long courseId;
    private String courseTitle;
    private Long learnerId;
    private String learnerName;
    private String learnerEmail;
    private EnrollmentStatus status;
    private LocalDateTime enrolledAt;
    private LocalDateTime completedAt;
}
