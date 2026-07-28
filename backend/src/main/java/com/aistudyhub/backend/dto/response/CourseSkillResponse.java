package com.aistudyhub.backend.dto.response;

import com.aistudyhub.backend.enums.CourseSkillSource;
import com.aistudyhub.backend.enums.CourseSkillStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Builder
public class CourseSkillResponse {
    private Long id;
    private Long courseId;
    private String name;
    private String description;
    private CourseSkillStatus status;
    private CourseSkillSource source;
    private List<CourseSkillCoverageResponse> coverages;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
