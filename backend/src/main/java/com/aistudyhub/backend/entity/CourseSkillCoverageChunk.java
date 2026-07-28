package com.aistudyhub.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "course_skill_coverage_chunks",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_skill_coverage_chunk",
                columnNames = {"coverage_id", "chunk_id"}
        ),
        indexes = {
                @Index(name = "idx_skill_coverage_chunks_coverage", columnList = "coverage_id"),
                @Index(name = "idx_skill_coverage_chunks_chunk", columnList = "chunk_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CourseSkillCoverageChunk {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "coverage_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private CourseSkillCoverage coverage;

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
