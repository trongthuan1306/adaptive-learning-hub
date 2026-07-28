package com.aistudyhub.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "quiz_attempts", indexes = {
        @Index(name = "idx_quiz_attempt_quiz", columnList = "quiz_id"),
        @Index(name = "idx_quiz_attempt_student", columnList = "student_id"),
        @Index(name = "idx_quiz_attempt_ai_queue", columnList = "status, ai_queued_at")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class QuizAttempt {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quiz_id", nullable = false)
    private Quiz quiz;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;
    @Column(nullable = false, length = 20)
    private String status;
    @Column(nullable = false)
    private LocalDateTime startedAt;
    private LocalDateTime submittedAt;
    private Integer durationSeconds;
    private Integer score;
    private Integer maxScore;
    private Double percentage;
    private Boolean passed;
    @Builder.Default
    @Column(nullable = false, columnDefinition = "boolean default true")
    private Boolean valid = true;
    private LocalDateTime invalidatedAt;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invalidated_by")
    private User invalidatedBy;
    @Builder.Default
    private Integer aiRetryCount = 0;
    private LocalDateTime aiQueuedAt;
    private LocalDateTime aiStartedAt;
    private LocalDateTime aiFinishedAt;
    @Column(columnDefinition = "TEXT")
    private String aiError;
}
