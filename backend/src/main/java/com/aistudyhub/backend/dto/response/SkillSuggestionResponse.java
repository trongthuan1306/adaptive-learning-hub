package com.aistudyhub.backend.dto.response;

import com.aistudyhub.backend.enums.SkillSuggestionStatus;
import com.aistudyhub.backend.enums.SkillSuggestionMatchType;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class SkillSuggestionResponse {
    private Long id;
    private Long courseId;
    private Long lessonId;
    private String lessonTitle;
    private Long documentId;
    private String documentTitle;
    private String suggestedName;
    private String description;
    private Double confidenceScore;
    private SkillSuggestionMatchType matchType;
    private Long matchedCourseSkillId;
    private String matchedCourseSkillName;
    private SkillSuggestionStatus status;
    private String rejectionReason;
    private LocalDateTime reviewedAt;
    private LocalDateTime createdAt;
}
