package com.aistudyhub.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class JoinCourseRequest {

    @NotBlank(message = "Enrollment password cannot be blank")
    @Size(max = 64, message = "Enrollment password is too long")
    private String enrollmentPassword;
}
