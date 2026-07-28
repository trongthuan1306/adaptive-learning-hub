package com.aistudyhub.backend.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "essay_rubric_criteria", indexes = {
        @Index(name = "idx_essay_criteria_rubric", columnList = "rubric_id"),
        @Index(name = "idx_essay_criteria_skill", columnList = "course_skill_id")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EssayRubricCriterion {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rubric_id", nullable = false)
    private EssayRubric rubric;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_skill_id", nullable = false)
    private CourseSkill courseSkill;
    @Column(nullable = false, length = 255)
    private String name;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;
    @Column(nullable = false)
    private Integer maxPoints;
    @Column(nullable = false)
    private Integer position;
}
