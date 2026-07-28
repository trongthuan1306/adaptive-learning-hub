package com.aistudyhub.backend.entity;

import com.aistudyhub.backend.enums.*;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "learning_paths",
        indexes = {
                @Index(name = "idx_learning_paths_course", columnList = "course_id"),
                @Index(name = "idx_learning_paths_student", columnList = "student_id"),
                @Index(name = "idx_learning_paths_status", columnList = "course_id, status")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LearningPath {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "strategy_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private CourseLearningStrategy strategy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "module_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private CourseModule module;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StudentClassification classification;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope_type", nullable = false, length = 20)
    private LearningPathScopeType scopeType;

    @Column(name = "scope_title", nullable = false, length = 255)
    private String scopeTitle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private LearningPathStatus status = LearningPathStatus.DRAFT;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String rationale;

    @Column(name = "target_mastery", nullable = false)
    private Integer targetMastery;

    @Column(name = "review_ratio", nullable = false)
    private Integer reviewRatio;

    @Column(name = "standard_ratio", nullable = false)
    private Integer standardRatio;

    @Column(name = "challenge_ratio", nullable = false)
    private Integer challengeRatio;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QuizDifficulty difficulty;

    @Column(name = "final_quiz_enabled", nullable = false)
    private Boolean finalQuizEnabled;

    @Column(name = "final_quiz_question_count", nullable = false)
    private Integer finalQuizQuestionCount;

    @Column(name = "final_essay_enabled", nullable = false)
    private Boolean finalEssayEnabled;

    @Column(name = "final_essay_question_count", nullable = false)
    private Integer finalEssayQuestionCount;

    @Column(name = "due_at")
    private LocalDateTime dueAt;

    @Column(name = "auto_regenerate", nullable = false)
    @Builder.Default
    private Boolean autoRegenerate = false;

    @Column(name = "regeneration_interval_days")
    private Integer regenerationIntervalDays;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "previous_path_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private LearningPath previousPath;

    @Column(name = "regeneration_attempted_at")
    private LocalDateTime regenerationAttemptedAt;

    @Column(name = "next_path_generated_at")
    private LocalDateTime nextPathGeneratedAt;

    @Column(name = "regeneration_error", columnDefinition = "TEXT")
    private String regenerationError;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "published_by")
    private User publishedBy;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "generated_at", nullable = false)
    private LocalDateTime generatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (status == null) status = LearningPathStatus.DRAFT;
        if (autoRegenerate == null) autoRegenerate = false;
        if (generatedAt == null) generatedAt = now;
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
