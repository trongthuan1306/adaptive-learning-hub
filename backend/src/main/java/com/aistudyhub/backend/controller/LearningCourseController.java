package com.aistudyhub.backend.controller;

import com.aistudyhub.backend.dto.request.*;
import com.aistudyhub.backend.dto.response.CourseEnrollmentResponse;
import com.aistudyhub.backend.dto.response.CourseResponse;
import com.aistudyhub.backend.service.LearningCourseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/learning/courses")
@RequiredArgsConstructor
public class LearningCourseController {

    private final LearningCourseService courseService;

    @PostMapping
    public ResponseEntity<CourseResponse> create(
            @Valid @RequestBody CourseCreateRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(courseService.createCourse(request));
    }

    @GetMapping("/teaching")
    public ResponseEntity<List<CourseResponse>> teaching() {
        return ResponseEntity.ok(courseService.getTeachingCourses());
    }

    @GetMapping("/available")
    public ResponseEntity<List<CourseResponse>> available() {
        return ResponseEntity.ok(courseService.getAvailableCourses());
    }

    @GetMapping("/enrolled")
    public ResponseEntity<List<CourseResponse>> enrolled() {
        return ResponseEntity.ok(courseService.getEnrolledCourses());
    }

    @GetMapping("/{courseId}")
    public ResponseEntity<CourseResponse> get(@PathVariable Long courseId) {
        return ResponseEntity.ok(courseService.getCourse(courseId));
    }

    @PutMapping("/{courseId}")
    public ResponseEntity<CourseResponse> update(
            @PathVariable Long courseId,
            @Valid @RequestBody CourseUpdateRequest request
    ) {
        return ResponseEntity.ok(courseService.updateCourse(courseId, request));
    }

    @PatchMapping("/{courseId}/status")
    public ResponseEntity<CourseResponse> updateStatus(
            @PathVariable Long courseId,
            @Valid @RequestBody CourseStatusUpdateRequest request
    ) {
        return ResponseEntity.ok(courseService.updateStatus(courseId, request));
    }

    @PatchMapping("/{courseId}/enrollment-password")
    public ResponseEntity<CourseResponse> updateEnrollmentPassword(
            @PathVariable Long courseId,
            @Valid @RequestBody CoursePasswordUpdateRequest request
    ) {
        return ResponseEntity.ok(
                courseService.updateEnrollmentPassword(courseId, request)
        );
    }

    @PostMapping("/{courseId}/join")
    public ResponseEntity<CourseEnrollmentResponse> join(
            @PathVariable Long courseId,
            @Valid @RequestBody JoinCourseRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(courseService.joinCourse(courseId, request));
    }

    @GetMapping("/{courseId}/learners")
    public ResponseEntity<List<CourseEnrollmentResponse>> learners(
            @PathVariable Long courseId
    ) {
        return ResponseEntity.ok(courseService.getCourseLearners(courseId));
    }
}
