package com.aistudyhub.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "course_skill_coverages",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_skill_coverage_skill_lesson",
                columnNames = {"course_skill_id", "lesson_id"}
        ),
        indexes = {
                @Index(name = "idx_skill_coverages_skill", columnList = "course_skill_id"),
                @Index(name = "idx_skill_coverages_lesson", columnList = "lesson_id"),
                @Index(name = "idx_skill_coverages_document", columnList = "document_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CourseSkillCoverage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_skill_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private CourseSkill courseSkill;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lesson_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private CourseLesson lesson;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Document document;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
