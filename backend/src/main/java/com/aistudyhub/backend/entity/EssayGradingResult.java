package com.aistudyhub.backend.entity;

import com.aistudyhub.backend.enums.EssayGradingStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.LocalDateTime;

@Entity
@Table(name = "essay_grading_results", uniqueConstraints =
        @UniqueConstraint(name = "uk_essay_grading_answer", columnNames = "answer_id"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EssayGradingResult {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "answer_id", nullable = false)
    private QuizAttemptAnswer answer;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EssayGradingStatus status;
    private Double aiTotalScore;
    private Double finalTotalScore;
    @Column(columnDefinition = "TEXT")
    private String aiOverallFeedback;
    @Column(columnDefinition = "TEXT")
    private String finalOverallFeedback;
    private Double aiConfidence;
    @Column(length = 120)
    private String modelName;
    @Column(length = 30)
    private String promptVersion;
    @Column(columnDefinition = "TEXT")
    private String rawAiResponse;
    @Column(columnDefinition = "TEXT")
    private String errorMessage;
    @Column(nullable = false)
    @ColumnDefault("false")
    private Boolean promptInjectionDetected;
    @Column(nullable = false, length = 20)
    @ColumnDefault("'NONE'")
    private String promptInjectionRiskLevel;
    @Column(columnDefinition = "TEXT")
    private String promptInjectionSignals;
    private LocalDateTime gradedAt;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewedBy;
    private LocalDateTime reviewedAt;
    private LocalDateTime releasedAt;
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (status == null) status = EssayGradingStatus.PENDING_AI;
        if (promptInjectionDetected == null) promptInjectionDetected = false;
        if (promptInjectionRiskLevel == null) promptInjectionRiskLevel = "NONE";
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
