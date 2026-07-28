package com.aistudyhub.backend.entity;

import com.aistudyhub.backend.enums.LessonContentType;
import com.aistudyhub.backend.enums.LessonStatus;
import com.aistudyhub.backend.enums.SkillExtractionStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "course_lessons",
        indexes = @Index(name = "idx_course_lessons_module_id", columnList = "module_id")
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CourseLesson {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "module_id", nullable = false)
    private CourseModule module;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "content_type", nullable = false, length = 30)
    private LessonContentType contentType;

    @Column(name = "content_text", columnDefinition = "TEXT")
    private String contentText;

    @Column(name = "resource_url", length = 2048)
    private String resourceUrl;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_id")
    private Document document;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private LessonStatus status = LessonStatus.DRAFT;

    @Column(nullable = false)
    private Integer position;

    @Enumerated(EnumType.STRING)
    @Column(name = "skill_extraction_status", nullable = false, length = 30)
    @Builder.Default
    private SkillExtractionStatus skillExtractionStatus =
            SkillExtractionStatus.NOT_STARTED;

    @Column(name = "skill_extraction_error", columnDefinition = "TEXT")
    private String skillExtractionError;

    @Column(name = "skill_extraction_attempted_at")
    private LocalDateTime skillExtractionAttemptedAt;

    @Column(name = "skill_extraction_completed_at")
    private LocalDateTime skillExtractionCompletedAt;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
        if (status == null) status = LessonStatus.DRAFT;
        if (skillExtractionStatus == null) {
            skillExtractionStatus = SkillExtractionStatus.NOT_STARTED;
        }
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
