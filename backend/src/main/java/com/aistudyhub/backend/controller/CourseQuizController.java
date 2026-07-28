package com.aistudyhub.backend.controller;

import com.aistudyhub.backend.dto.coursequiz.CourseQuizDtos.*;
import com.aistudyhub.backend.service.CourseQuizService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/learning/courses/{courseId}/quizzes")
@RequiredArgsConstructor
public class CourseQuizController {
    private final CourseQuizService service;

    @GetMapping public List<QuizView> list(@PathVariable Long courseId) { return service.list(courseId); }
    @PostMapping("/manual")
    public ResponseEntity<QuizView> create(@PathVariable Long courseId, @Valid @RequestBody CreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createManual(courseId, request));
    }
    @PostMapping("/generate")
    public ResponseEntity<QuizView> generate(@PathVariable Long courseId, @Valid @RequestBody AiCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createWithAi(courseId, request));
    }
    @PostMapping("/{quizId}/publish")
    public QuizView publish(@PathVariable Long courseId, @PathVariable Long quizId) {
        return service.publish(courseId, quizId);
    }
    @PutMapping("/{quizId}")
    public QuizView update(
            @PathVariable Long courseId,
            @PathVariable Long quizId,
            @Valid @RequestBody UpdateRequest request
    ) {
        return service.updateDraft(courseId, quizId, request);
    }
    @DeleteMapping("/{quizId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long courseId, @PathVariable Long quizId) {
        service.deleteDraft(courseId, quizId);
    }
    @PatchMapping("/{quizId}/review")
    public QuizView setReview(@PathVariable Long courseId, @PathVariable Long quizId,
                              @RequestParam boolean enabled) {
        return service.setReviewEnabled(courseId, quizId, enabled);
    }
    @PostMapping("/{quizId}/attempts")
    public StartResponse start(@PathVariable Long courseId, @PathVariable Long quizId) {
        return service.start(courseId, quizId);
    }
    @PostMapping("/{quizId}/attempts/{attemptId}/submit")
    public AttemptResult submit(@PathVariable Long courseId, @PathVariable Long quizId,
                                @PathVariable Long attemptId, @Valid @RequestBody SubmitRequest request) {
        return service.submit(courseId, quizId, attemptId, request);
    }
    @PostMapping("/{quizId}/attempts/{attemptId}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable Long courseId, @PathVariable Long quizId,
                       @PathVariable Long attemptId) {
        service.cancel(courseId, quizId, attemptId);
    }
    @PostMapping("/{quizId}/attempts/{attemptId}/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@PathVariable Long courseId, @PathVariable Long quizId,
                      @PathVariable Long attemptId) {
        service.resetAttempt(courseId, quizId, attemptId);
    }
    @GetMapping("/{quizId}/attempt-statuses")
    public List<AttemptStatusView> attemptStatuses(
            @PathVariable Long courseId,
            @PathVariable Long quizId
    ) {
        return service.attemptStatuses(courseId, quizId);
    }
    @GetMapping("/{quizId}/results")
    public List<AttemptResult> results(@PathVariable Long courseId, @PathVariable Long quizId) {
        return service.results(courseId, quizId);
    }
    @GetMapping("/my-attempts")
    public List<AttemptResult> myAttempts(@PathVariable Long courseId) {
        return service.studentHistory(courseId);
    }
}
