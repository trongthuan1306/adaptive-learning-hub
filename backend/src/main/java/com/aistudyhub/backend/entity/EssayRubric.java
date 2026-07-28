package com.aistudyhub.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "essay_rubrics", uniqueConstraints =
        @UniqueConstraint(name = "uk_essay_rubric_question_version",
                columnNames = {"question_id", "version"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EssayRubric {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id", nullable = false)
    private QuizQuestion question;
    @Column(nullable = false)
    private Integer version;
    @Column(nullable = false)
    private Integer totalPoints;
    @Column(nullable = false)
    private Boolean active;
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (version == null) version = 1;
        if (active == null) active = true;
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
