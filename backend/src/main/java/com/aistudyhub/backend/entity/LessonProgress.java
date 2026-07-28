package com.aistudyhub.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "lesson_progress",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_lesson_progress",
                columnNames = {"lesson_id", "learner_id"}
        ),
        indexes = {
                @Index(name = "idx_lesson_progress_lesson_id", columnList = "lesson_id"),
                @Index(name = "idx_lesson_progress_learner_id", columnList = "learner_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LessonProgress {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lesson_id", nullable = false)
    private CourseLesson lesson;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "learner_id", nullable = false)
    private User learner;

    @Column(nullable = false)
    private LocalDateTime completedAt;

    @PrePersist
    void prePersist() {
        if (completedAt == null) completedAt = LocalDateTime.now();
    }
}
