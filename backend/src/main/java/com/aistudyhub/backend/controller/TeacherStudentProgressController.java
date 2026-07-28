package com.aistudyhub.backend.controller;

import com.aistudyhub.backend.dto.response.StudentCourseProgressResponse;
import com.aistudyhub.backend.dto.response.ClassDashboardSummaryResponse;
import com.aistudyhub.backend.service.TeacherStudentProgressService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/learning/courses/{courseId}/learners")
@RequiredArgsConstructor
public class TeacherStudentProgressController {
    private final TeacherStudentProgressService service;

    @GetMapping("/progress")
    public List<StudentCourseProgressResponse> classProgress(
            @PathVariable Long courseId
    ) {
        return service.getClassProgress(courseId);
    }

    @GetMapping("/dashboard")
    public ClassDashboardSummaryResponse dashboard(@PathVariable Long courseId) {
        return service.getDashboardSummary(courseId);
    }

    @GetMapping("/{studentId}/progress")
    public StudentCourseProgressResponse progress(
            @PathVariable Long courseId,
            @PathVariable Long studentId
    ) {
        return service.getProgress(courseId, studentId);
    }
}
