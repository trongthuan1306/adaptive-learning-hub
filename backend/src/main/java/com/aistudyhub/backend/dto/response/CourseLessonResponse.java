package com.aistudyhub.backend.dto.response;

import com.aistudyhub.backend.enums.LessonContentType;
import com.aistudyhub.backend.enums.LessonStatus;
import com.aistudyhub.backend.enums.SkillExtractionStatus;
import com.aistudyhub.backend.entity.DocumentProcessStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class CourseLessonResponse {
    private Long id;
    private Long moduleId;
    private String title;
    private String description;
    private LessonContentType contentType;
    private String contentText;
    private String resourceUrl;
    private Long documentId;
    private String documentTitle;
    private String documentFileType;
    private DocumentProcessStatus documentProcessStatus;
    private LessonStatus status;
    private Integer position;
    private SkillExtractionStatus skillExtractionStatus;
    private String skillExtractionError;
    private LocalDateTime skillExtractionAttemptedAt;
    private LocalDateTime skillExtractionCompletedAt;
    private boolean completed;
    private LocalDateTime completedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
