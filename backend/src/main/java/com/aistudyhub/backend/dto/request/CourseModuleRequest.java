package com.aistudyhub.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CourseModuleRequest {
    @NotBlank(message = "Module title cannot be blank")
    @Size(max = 255, message = "Module title must not exceed 255 characters")
    private String title;

    @Size(max = 5000, message = "Module description must not exceed 5000 characters")
    private String description;
}
