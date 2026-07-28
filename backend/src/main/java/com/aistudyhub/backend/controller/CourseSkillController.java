package com.aistudyhub.backend.controller;

import com.aistudyhub.backend.dto.request.CourseSkillRequest;
import com.aistudyhub.backend.dto.request.SkillSuggestionReviewRequest;
import com.aistudyhub.backend.dto.response.CourseSkillResponse;
import com.aistudyhub.backend.dto.response.SkillSuggestionResponse;
import com.aistudyhub.backend.service.CourseSkillService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/learning/courses/{courseId}")
@RequiredArgsConstructor
public class CourseSkillController {
    private final CourseSkillService skillService;

    @GetMapping("/skills")
    public ResponseEntity<List<CourseSkillResponse>> skills(
            @PathVariable Long courseId
    ) {
        return ResponseEntity.ok(skillService.getSkills(courseId));
    }

    @PostMapping("/skills")
    public ResponseEntity<CourseSkillResponse> create(
            @PathVariable Long courseId,
            @Valid @RequestBody CourseSkillRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(skillService.createSkill(courseId, request));
    }

    @PutMapping("/skills/{skillId}")
    public ResponseEntity<CourseSkillResponse> update(
            @PathVariable Long courseId,
            @PathVariable Long skillId,
            @Valid @RequestBody CourseSkillRequest request
    ) {
        return ResponseEntity.ok(
                skillService.updateSkill(courseId, skillId, request)
        );
    }

    @DeleteMapping("/skills/{skillId}")
    public ResponseEntity<Void> archive(
            @PathVariable Long courseId,
            @PathVariable Long skillId
    ) {
        skillService.archiveSkill(courseId, skillId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/skill-suggestions")
    public ResponseEntity<List<SkillSuggestionResponse>> suggestions(
            @PathVariable Long courseId
    ) {
        return ResponseEntity.ok(skillService.getSuggestions(courseId));
    }

    @PostMapping("/skill-suggestions/{suggestionId}/accept")
    public ResponseEntity<CourseSkillResponse> accept(
            @PathVariable Long courseId,
            @PathVariable Long suggestionId,
            @RequestBody SkillSuggestionReviewRequest request
    ) {
        return ResponseEntity.ok(
                skillService.acceptSuggestion(courseId, suggestionId, request)
        );
    }

    @PostMapping("/skill-suggestions/{suggestionId}/reject")
    public ResponseEntity<SkillSuggestionResponse> reject(
            @PathVariable Long courseId,
            @PathVariable Long suggestionId,
            @RequestBody SkillSuggestionReviewRequest request
    ) {
        return ResponseEntity.ok(
                skillService.rejectSuggestion(courseId, suggestionId, request)
        );
    }
}
