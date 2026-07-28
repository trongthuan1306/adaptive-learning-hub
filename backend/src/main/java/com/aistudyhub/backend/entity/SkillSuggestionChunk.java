package com.aistudyhub.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "skill_suggestion_chunks",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_skill_suggestion_chunk",
                columnNames = {"suggestion_id", "chunk_id"}
        ),
        indexes = {
                @Index(name = "idx_skill_suggestion_chunks_suggestion", columnList = "suggestion_id"),
                @Index(name = "idx_skill_suggestion_chunks_chunk", columnList = "chunk_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SkillSuggestionChunk {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "suggestion_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private SkillSuggestion suggestion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "chunk_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private DocumentChunk chunk;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
