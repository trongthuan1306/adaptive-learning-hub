package com.aistudyhub.backend.dto.request;

import com.aistudyhub.backend.enums.LessonStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LessonStatusUpdateRequest {
    @NotNull(message = "Lesson status is required")
    private LessonStatus status;
}
