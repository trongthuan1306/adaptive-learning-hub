package com.aistudyhub.backend.entity;

import com.aistudyhub.backend.enums.StudentClassification;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "student_classification_history",
        indexes = {
                @Index(name = "idx_classification_history_student_course",
                        columnList = "student_id, course_id, changed_at"),
                @Index(name = "idx_classification_history_course",
                        columnList = "course_id, current_classification")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StudentClassificationHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_classification", nullable = false, length = 30)
    private StudentClassification previousClassification;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_classification", nullable = false, length = 30)
    private StudentClassification currentClassification;

    @Column(nullable = false)
    private Double overallScore;

    @Column(nullable = false)
    private Double masteryAverage;

    @Column(nullable = false)
    private Double recentQuizAverage;

    @Column(nullable = false)
    private Double lessonCompletionPercentage;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Column(nullable = false, updatable = false)
    private LocalDateTime changedAt;

    @PrePersist
    void prePersist() {
        if (changedAt == null) changedAt = LocalDateTime.now();
    }
}
