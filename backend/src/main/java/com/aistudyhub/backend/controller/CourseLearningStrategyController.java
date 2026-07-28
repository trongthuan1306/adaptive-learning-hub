package com.aistudyhub.backend.controller;

import com.aistudyhub.backend.dto.request.CourseLearningStrategyRequest;
import com.aistudyhub.backend.dto.response.CourseClassificationOverviewResponse;
import com.aistudyhub.backend.dto.response.CourseLearningStrategyResponse;
import com.aistudyhub.backend.enums.StudentClassification;
import com.aistudyhub.backend.service.CourseLearningStrategyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/learning/courses/{courseId}")
@RequiredArgsConstructor
public class CourseLearningStrategyController {

    private final CourseLearningStrategyService strategyService;

    @GetMapping("/learning-strategies")
    public ResponseEntity<List<CourseLearningStrategyResponse>> strategies(
            @PathVariable Long courseId
    ) {
        return ResponseEntity.ok(strategyService.getStrategies(courseId));
    }

    @PutMapping("/learning-strategies/{classification}")
    public ResponseEntity<CourseLearningStrategyResponse> update(
            @PathVariable Long courseId,
            @PathVariable StudentClassification classification,
            @Valid @RequestBody CourseLearningStrategyRequest request
    ) {
        return ResponseEntity.ok(
                strategyService.updateStrategy(courseId, classification, request)
        );
    }

    @GetMapping("/classification-groups")
    public ResponseEntity<CourseClassificationOverviewResponse> groups(
            @PathVariable Long courseId
    ) {
        return ResponseEntity.ok(
                strategyService.getClassificationOverview(courseId)
        );
    }
}
