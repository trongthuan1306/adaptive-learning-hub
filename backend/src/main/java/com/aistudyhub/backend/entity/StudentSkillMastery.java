package com.aistudyhub.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "student_skill_mastery", uniqueConstraints =
        @UniqueConstraint(name = "uk_student_course_skill", columnNames = {"student_id", "course_skill_id"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class StudentSkillMastery {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_skill_id", nullable = false)
    private CourseSkill courseSkill;
    @Column(nullable = false)
    private Double masteryScore;
    @Column(nullable = false)
    private Integer assessmentCount;
    @Column(nullable = false)
    private Integer correctCount;
    @Column(nullable = false)
    private Integer incorrectCount;
    @Column(nullable = false)
    private LocalDateTime lastAssessedAt;
}
