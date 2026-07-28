package com.aistudyhub.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(
        name = "learning_path_target_skills",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_learning_path_target_skill",
                columnNames = {"learning_path_id", "course_skill_id"}
        )
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LearningPathTargetSkill {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "learning_path_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private LearningPath learningPath;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_skill_id", nullable = false)
    private CourseSkill courseSkill;

    @Column(name = "current_mastery", nullable = false)
    private Double currentMastery;

    @Column(name = "target_mastery", nullable = false)
    private Double targetMastery;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String reason;
}
