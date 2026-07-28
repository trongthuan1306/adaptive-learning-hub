package com.aistudyhub.backend.dto.request;

import com.aistudyhub.backend.enums.CourseStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CourseStatusUpdateRequest {

    @NotNull(message = "Course status is required")
    private CourseStatus status;
}
