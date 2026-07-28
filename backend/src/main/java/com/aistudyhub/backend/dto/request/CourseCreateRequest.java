package com.aistudyhub.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CourseCreateRequest {

    @NotBlank(message = "Course title cannot be blank")
    @Size(max = 255, message = "Course title is too long")
    private String title;

    @Size(max = 5000, message = "Course description is too long")
    private String description;

    @NotBlank(message = "Enrollment password cannot be blank")
    @Size(min = 6, max = 64, message = "Enrollment password must contain 6 to 64 characters")
    private String enrollmentPassword;
}
