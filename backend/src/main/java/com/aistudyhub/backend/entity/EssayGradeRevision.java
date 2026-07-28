package com.aistudyhub.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "essay_grade_revisions", indexes =
        @Index(name = "idx_essay_grade_revisions_result",
                columnList = "grading_result_id, created_at"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EssayGradeRevision {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "grading_result_id", nullable = false)
    private EssayGradingResult gradingResult;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private User teacher;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String snapshotBefore;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String snapshotAfter;
    @Column(columnDefinition = "TEXT")
    private String note;
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
