package com.aistudyhub.backend.dto.request;

import com.aistudyhub.backend.enums.LessonContentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CourseLessonRequest {
    @NotBlank(message = "Lesson title cannot be blank")
    @Size(max = 255, message = "Lesson title must not exceed 255 characters")
    private String title;

    @Size(max = 5000, message = "Lesson description must not exceed 5000 characters")
    private String description;

    @NotNull(message = "Content type is required")
    private LessonContentType contentType;

    @Size(max = 100000, message = "Lesson content is too long")
    private String contentText;

    @Size(max = 2048, message = "Resource URL is too long")
    private String resourceUrl;

    private Long documentId;
}
