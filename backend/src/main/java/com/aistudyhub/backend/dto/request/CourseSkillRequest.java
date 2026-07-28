package com.aistudyhub.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class CourseSkillRequest {
    @NotBlank(message = "Skill name cannot be blank")
    @Size(max = 255, message = "Skill name must not exceed 255 characters")
    private String name;

    @Size(max = 5000, message = "Skill description must not exceed 5000 characters")
    private String description;

    @Size(max = 500, message = "A skill cannot cover more than 500 lessons")
    private List<@Positive(message = "Lesson ID must be positive") Long> lessonIds;
}
