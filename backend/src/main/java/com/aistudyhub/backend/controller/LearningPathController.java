package com.aistudyhub.backend.controller;

import com.aistudyhub.backend.dto.learningpath.LearningPathDtos.*;
import com.aistudyhub.backend.service.LearningPathService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/learning/courses/{courseId}/learning-paths")
@RequiredArgsConstructor
public class LearningPathController {

    private final LearningPathService learningPathService;

    @PostMapping("/generate")
    public ResponseEntity<PathView> generate(
            @PathVariable Long courseId,
            @Valid @RequestBody GenerateRequest request
    ) {
        return ResponseEntity.ok(learningPathService.generate(courseId, request));
    }

    @GetMapping
    public ResponseEntity<List<PathView>> list(
            @PathVariable Long courseId,
            @RequestParam(required = false) Long studentId
    ) {
        return ResponseEntity.ok(learningPathService.list(courseId, studentId));
    }

    @GetMapping("/{pathId}")
    public ResponseEntity<PathView> get(
            @PathVariable Long courseId,
            @PathVariable Long pathId
    ) {
        return ResponseEntity.ok(learningPathService.get(courseId, pathId));
    }

    @PutMapping("/{pathId}")
    public ResponseEntity<PathView> update(
            @PathVariable Long courseId,
            @PathVariable Long pathId,
            @Valid @RequestBody UpdateRequest request
    ) {
        return ResponseEntity.ok(
                learningPathService.update(courseId, pathId, request)
        );
    }

    @PostMapping("/{pathId}/publish")
    public ResponseEntity<PathView> publish(
            @PathVariable Long courseId,
            @PathVariable Long pathId
    ) {
        return ResponseEntity.ok(
                learningPathService.publish(courseId, pathId)
        );
    }

    @DeleteMapping("/{pathId}")
    public ResponseEntity<Void> delete(
            @PathVariable Long courseId,
            @PathVariable Long pathId
    ) {
        learningPathService.deleteDraft(courseId, pathId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{pathId}/activities/{activityId}/complete")
    public ResponseEntity<PathView> completeActivity(
            @PathVariable Long courseId,
            @PathVariable Long pathId,
            @PathVariable Long activityId
    ) {
        return ResponseEntity.ok(
                learningPathService.completeActivity(
                        courseId,
                        pathId,
                        activityId
                )
        );
    }

    @PostMapping("/{pathId}/assessments/{assessmentId}/reset")
    public ResponseEntity<PathView> resetAssessment(
            @PathVariable Long courseId,
            @PathVariable Long pathId,
            @PathVariable Long assessmentId
    ) {
        return ResponseEntity.ok(
                learningPathService.resetAssessment(
                        courseId, pathId, assessmentId
                )
        );
    }
}
