package com.aistudyhub.backend.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SkillSuggestionReviewRequest {
    @Size(max = 255)
    private String name;
    @Size(max = 5000)
    private String description;
    @Size(max = 255)
    private String reason;
}
