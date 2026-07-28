package com.aistudyhub.backend.entity;

import com.aistudyhub.backend.enums.StudentClassification;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "student_course_classifications",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_student_course_classification",
                columnNames = {"student_id", "course_id"}
        ),
        indexes = {
                @Index(name = "idx_student_classification_course", columnList = "course_id"),
                @Index(name = "idx_student_classification_group", columnList = "course_id, classification")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StudentCourseClassification {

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
    @Column(nullable = false, length = 30)
    private StudentClassification classification;

    @Column(nullable = false)
    private Double overallScore;

    @Column(nullable = false)
    private Double masteryAverage;

    @Column(nullable = false)
    private Double recentQuizAverage;

    @Column(nullable = false)
    private Double lessonCompletionPercentage;

    @Column(nullable = false)
    private Integer completedQuizCount;

    @Column(nullable = false)
    private Integer assessedSkillCount;

    @Column(nullable = false)
    private Integer answeredQuestionCount;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Column(nullable = false)
    private LocalDateTime classifiedAt;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (classification == null) classification = StudentClassification.UNASSESSED;
        if (classifiedAt == null) classifiedAt = now;
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
