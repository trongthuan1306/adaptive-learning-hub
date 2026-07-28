package com.aistudyhub.backend.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "essay_criterion_grades", uniqueConstraints =
        @UniqueConstraint(name = "uk_essay_result_criterion",
                columnNames = {"grading_result_id", "criterion_id"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EssayCriterionGrade {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "grading_result_id", nullable = false)
    private EssayGradingResult gradingResult;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "criterion_id", nullable = false)
    private EssayRubricCriterion criterion;
    @Column(nullable = false)
    private Double aiScore;
    @Column(nullable = false)
    private Double finalScore;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String aiReason;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String finalReason;
    @Column(columnDefinition = "TEXT")
    private String aiEvidence;
    @Column(columnDefinition = "TEXT")
    private String finalEvidence;
    @Column(columnDefinition = "TEXT")
    private String aiImprovement;
    @Column(columnDefinition = "TEXT")
    private String finalImprovement;
    private Double aiConfidence;
    @Column(columnDefinition = "TEXT")
    private String teacherNote;
    @Column(nullable = false)
    private Boolean edited;
}
