package com.aistudyhub.backend.controller;

import com.aistudyhub.backend.dto.courseessay.CourseEssayDtos.*;
import com.aistudyhub.backend.service.CourseEssayService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/learning/courses/{courseId}/essays")
@RequiredArgsConstructor
public class CourseEssayController {
    private final CourseEssayService service;

    @GetMapping
    public List<EssayView> list(@PathVariable Long courseId) {
        return service.list(courseId);
    }

    @PostMapping
    public ResponseEntity<EssayView> create(
            @PathVariable Long courseId,
            @Valid @RequestBody CreateRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(courseId, request));
    }

    @PostMapping("/generate-draft")
    public AiDraftResponse generateDraft(
            @PathVariable Long courseId,
            @Valid @RequestBody AiDraftRequest request
    ) {
        return service.generateDraft(courseId, request);
    }

    @PostMapping("/{essayId}/publish")
    public EssayView publish(
            @PathVariable Long courseId,
            @PathVariable Long essayId
    ) {
        return service.publish(courseId, essayId);
    }

    @PutMapping("/{essayId}")
    public EssayView update(
            @PathVariable Long courseId,
            @PathVariable Long essayId,
            @Valid @RequestBody UpdateRequest request
    ) {
        return service.updateDraft(courseId, essayId, request);
    }

    @DeleteMapping("/{essayId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @PathVariable Long courseId,
            @PathVariable Long essayId
    ) {
        service.deleteDraft(courseId, essayId);
    }

    @PostMapping("/{essayId}/attempts")
    public StartResponse start(
            @PathVariable Long courseId,
            @PathVariable Long essayId
    ) {
        return service.start(courseId, essayId);
    }

    @PostMapping("/{essayId}/attempts/{attemptId}/submit")
    public SubmissionView submit(
            @PathVariable Long courseId,
            @PathVariable Long essayId,
            @PathVariable Long attemptId,
            @Valid @RequestBody SubmitRequest request
    ) {
        return service.submit(courseId, essayId, attemptId, request);
    }

    @PostMapping("/{essayId}/attempts/{attemptId}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(
            @PathVariable Long courseId,
            @PathVariable Long essayId,
            @PathVariable Long attemptId
    ) {
        service.cancel(courseId, essayId, attemptId);
    }

    @PostMapping("/{essayId}/attempts/{attemptId}/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(
            @PathVariable Long courseId,
            @PathVariable Long essayId,
            @PathVariable Long attemptId
    ) {
        service.resetAttempt(courseId, essayId, attemptId);
    }

    @GetMapping("/{essayId}/submissions")
    public List<SubmissionView> submissions(
            @PathVariable Long courseId,
            @PathVariable Long essayId
    ) {
        return service.submissions(courseId, essayId);
    }

    @GetMapping("/{essayId}/roster")
    public List<RosterItemView> roster(
            @PathVariable Long courseId,
            @PathVariable Long essayId
    ) {
        return service.roster(courseId, essayId);
    }

    @PostMapping("/{essayId}/ai-grading/queue")
    public ResponseEntity<AiQueueResponse> queueForAi(
            @PathVariable Long courseId,
            @PathVariable Long essayId,
            @Valid @RequestBody AiQueueRequest request
    ) {
        return ResponseEntity.accepted()
                .body(service.queueForAi(courseId, essayId, request));
    }

    @PostMapping("/{essayId}/submissions/{attemptId}/manual-grading")
    public SubmissionView startManualGrading(
            @PathVariable Long courseId,
            @PathVariable Long essayId,
            @PathVariable Long attemptId
    ) {
        return service.startManualGrading(courseId, essayId, attemptId);
    }

    @PutMapping("/{essayId}/submissions/{attemptId}/grading")
    public SubmissionView updateGrading(
            @PathVariable Long courseId,
            @PathVariable Long essayId,
            @PathVariable Long attemptId,
            @Valid @RequestBody UpdateGradingRequest request
    ) {
        return service.updateGrading(courseId, essayId, attemptId, request);
    }

    @PostMapping("/{essayId}/submissions/{attemptId}/reopen")
    public SubmissionView reopenGrading(
            @PathVariable Long courseId,
            @PathVariable Long essayId,
            @PathVariable Long attemptId
    ) {
        return service.reopenGrading(courseId, essayId, attemptId);
    }

    @PostMapping("/{essayId}/submissions/{attemptId}/approve")
    public SubmissionView approve(
            @PathVariable Long courseId,
            @PathVariable Long essayId,
            @PathVariable Long attemptId
    ) {
        return service.approve(courseId, essayId, attemptId);
    }

    @PostMapping("/{essayId}/submissions/{attemptId}/release")
    public SubmissionView release(
            @PathVariable Long courseId,
            @PathVariable Long essayId,
            @PathVariable Long attemptId
    ) {
        return service.release(courseId, essayId, attemptId);
    }

    @GetMapping("/my-submissions")
    public List<SubmissionView> mySubmissions(@PathVariable Long courseId) {
        return service.mySubmissions(courseId);
    }
}
