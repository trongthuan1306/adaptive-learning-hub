package com.aistudyhub.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CoursePasswordUpdateRequest {

    @NotBlank(message = "New enrollment password cannot be blank")
    @Size(min = 6, max = 64, message = "Enrollment password must contain 6 to 64 characters")
    private String newEnrollmentPassword;
}
