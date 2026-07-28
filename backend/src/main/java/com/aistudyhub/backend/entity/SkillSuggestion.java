package com.aistudyhub.backend.entity;

import com.aistudyhub.backend.enums.SkillSuggestionStatus;
import com.aistudyhub.backend.enums.SkillSuggestionMatchType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "skill_suggestions",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_skill_suggestion_lesson_name",
                columnNames = {"course_id", "lesson_id", "normalized_name"}
        ),
        indexes = {
                @Index(name = "idx_skill_suggestions_course", columnList = "course_id"),
                @Index(name = "idx_skill_suggestions_status", columnList = "status")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SkillSuggestion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lesson_id", nullable = false)
    private CourseLesson lesson;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_id")
    private Document document;

    @Column(name = "suggested_name", nullable = false, length = 255)
    private String suggestedName;

    @Column(name = "normalized_name", nullable = false, length = 255)
    private String normalizedName;

    @Enumerated(EnumType.STRING)
    @Column(name = "match_type", nullable = false, length = 20)
    @Builder.Default
    private SkillSuggestionMatchType matchType = SkillSuggestionMatchType.NEW;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "matched_course_skill_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private CourseSkill matchedCourseSkill;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "confidence_score", nullable = false)
    private Double confidenceScore;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private SkillSuggestionStatus status = SkillSuggestionStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewedBy;

    private String rejectionReason;
    private LocalDateTime reviewedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        if (matchType == null) matchType = SkillSuggestionMatchType.NEW;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
