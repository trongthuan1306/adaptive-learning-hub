package com.aistudyhub.backend.controller;

import com.aistudyhub.backend.dto.request.*;
import com.aistudyhub.backend.dto.response.CourseLessonResponse;
import com.aistudyhub.backend.dto.response.CourseModuleResponse;
import com.aistudyhub.backend.dto.response.CourseProgressResponse;
import com.aistudyhub.backend.service.CourseContentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/learning")
@RequiredArgsConstructor
public class CourseContentController {

    private final CourseContentService contentService;

    @GetMapping("/courses/{courseId}/content")
    public ResponseEntity<List<CourseModuleResponse>> content(
            @PathVariable Long courseId
    ) {
        return ResponseEntity.ok(contentService.getCourseContent(courseId));
    }

    @PostMapping("/courses/{courseId}/modules")
    public ResponseEntity<CourseModuleResponse> createModule(
            @PathVariable Long courseId,
            @Valid @RequestBody CourseModuleRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(contentService.createModule(courseId, request));
    }

    @PutMapping("/courses/{courseId}/modules/{moduleId}")
    public ResponseEntity<CourseModuleResponse> updateModule(
            @PathVariable Long courseId,
            @PathVariable Long moduleId,
            @Valid @RequestBody CourseModuleRequest request
    ) {
        return ResponseEntity.ok(
                contentService.updateModule(courseId, moduleId, request)
        );
    }

    @DeleteMapping("/courses/{courseId}/modules/{moduleId}")
    public ResponseEntity<Void> deleteModule(
            @PathVariable Long courseId,
            @PathVariable Long moduleId
    ) {
        contentService.deleteModule(courseId, moduleId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/courses/{courseId}/modules/{moduleId}/position")
    public ResponseEntity<List<CourseModuleResponse>> moveModule(
            @PathVariable Long courseId,
            @PathVariable Long moduleId,
            @Valid @RequestBody PositionUpdateRequest request
    ) {
        return ResponseEntity.ok(
                contentService.moveModule(courseId, moduleId, request)
        );
    }

    @PostMapping("/courses/{courseId}/modules/{moduleId}/lessons")
    public ResponseEntity<CourseLessonResponse> createLesson(
            @PathVariable Long courseId,
            @PathVariable Long moduleId,
            @Valid @RequestBody CourseLessonRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(contentService.createLesson(courseId, moduleId, request));
    }

    @PutMapping("/courses/{courseId}/modules/{moduleId}/lessons/{lessonId}")
    public ResponseEntity<CourseLessonResponse> updateLesson(
            @PathVariable Long courseId,
            @PathVariable Long moduleId,
            @PathVariable Long lessonId,
            @Valid @RequestBody CourseLessonRequest request
    ) {
        return ResponseEntity.ok(
                contentService.updateLesson(courseId, moduleId, lessonId, request)
        );
    }

    @DeleteMapping("/courses/{courseId}/modules/{moduleId}/lessons/{lessonId}")
    public ResponseEntity<Void> deleteLesson(
            @PathVariable Long courseId,
            @PathVariable Long moduleId,
            @PathVariable Long lessonId
    ) {
        contentService.deleteLesson(courseId, moduleId, lessonId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/courses/{courseId}/modules/{moduleId}/lessons/{lessonId}/position")
    public ResponseEntity<CourseModuleResponse> moveLesson(
            @PathVariable Long courseId,
            @PathVariable Long moduleId,
            @PathVariable Long lessonId,
            @Valid @RequestBody PositionUpdateRequest request
    ) {
        return ResponseEntity.ok(
                contentService.moveLesson(
                        courseId,
                        moduleId,
                        lessonId,
                        request
                )
        );
    }

    @PatchMapping("/courses/{courseId}/modules/{moduleId}/lessons/{lessonId}/status")
    public ResponseEntity<CourseLessonResponse> updateLessonStatus(
            @PathVariable Long courseId,
            @PathVariable Long moduleId,
            @PathVariable Long lessonId,
            @Valid @RequestBody LessonStatusUpdateRequest request
    ) {
        return ResponseEntity.ok(
                contentService.updateLessonStatus(
                        courseId,
                        moduleId,
                        lessonId,
                        request
                )
        );
    }

    @PostMapping(
            "/courses/{courseId}/modules/{moduleId}/lessons/{lessonId}"
                    + "/skill-extraction/retry"
    )
    public ResponseEntity<CourseLessonResponse> retrySkillExtraction(
            @PathVariable Long courseId,
            @PathVariable Long moduleId,
            @PathVariable Long lessonId
    ) {
        return ResponseEntity.accepted().body(
                contentService.retrySkillExtraction(courseId, moduleId, lessonId)
        );
    }

    @PostMapping("/lessons/{lessonId}/completion")
    public ResponseEntity<CourseProgressResponse> complete(
            @PathVariable Long lessonId
    ) {
        return ResponseEntity.ok(contentService.markLessonComplete(lessonId));
    }

    @DeleteMapping("/lessons/{lessonId}/completion")
    public ResponseEntity<CourseProgressResponse> incomplete(
            @PathVariable Long lessonId
    ) {
        return ResponseEntity.ok(contentService.markLessonIncomplete(lessonId));
    }

    @GetMapping("/courses/{courseId}/progress")
    public ResponseEntity<CourseProgressResponse> progress(
            @PathVariable Long courseId
    ) {
        return ResponseEntity.ok(contentService.getProgress(courseId));
    }
}
