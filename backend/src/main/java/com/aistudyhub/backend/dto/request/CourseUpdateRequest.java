package com.aistudyhub.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CourseUpdateRequest {

    @NotBlank(message = "Course title cannot be blank")
    @Size(max = 255, message = "Course title is too long")
    private String title;

    @Size(max = 5000, message = "Course description is too long")
    private String description;
}
