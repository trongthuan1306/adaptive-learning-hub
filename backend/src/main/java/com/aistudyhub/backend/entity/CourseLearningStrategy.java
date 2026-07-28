package com.aistudyhub.backend.entity;

import com.aistudyhub.backend.enums.QuizDifficulty;
import com.aistudyhub.backend.enums.StudentClassification;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "course_learning_strategies",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_course_learning_strategy_group",
                columnNames = {"course_id", "classification"}
        ),
        indexes = @Index(
                name = "idx_course_learning_strategies_course",
                columnList = "course_id"
        )
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CourseLearningStrategy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StudentClassification classification;

    @Column(nullable = false, length = 120)
    private String displayName;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String objective;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String teachingGuidance;

    @Column(nullable = false)
    private Integer targetSkillCount;

    @Column(name = "lesson_count", nullable = false)
    private Integer activityCount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QuizDifficulty difficulty;

    @Column(nullable = false)
    private Integer reviewRatio;

    @Column(nullable = false)
    private Integer challengeRatio;

    @Column(nullable = false)
    private Integer masteryTarget;

    @Column(
            name = "final_quiz_enabled",
            nullable = false,
            columnDefinition = "BOOLEAN DEFAULT TRUE"
    )
    @Builder.Default
    private Boolean finalQuizEnabled = true;

    @Column(name = "final_quiz_question_count", nullable = false)
    private Integer finalQuizQuestionCount;

    @Column(
            name = "final_essay_enabled",
            nullable = false,
            columnDefinition = "BOOLEAN DEFAULT FALSE"
    )
    @Builder.Default
    private Boolean finalEssayEnabled = false;

    @Column(
            name = "final_essay_question_count",
            nullable = false,
            columnDefinition = "INTEGER DEFAULT 0"
    )
    @Builder.Default
    private Integer finalEssayQuestionCount = 0;

    @Column(nullable = false)
    @Builder.Default
    private Boolean active = true;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
        if (active == null) active = true;
        if (finalQuizEnabled == null) finalQuizEnabled = true;
        if (finalEssayEnabled == null) finalEssayEnabled = false;
        if (finalEssayQuestionCount == null) finalEssayQuestionCount = 0;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
