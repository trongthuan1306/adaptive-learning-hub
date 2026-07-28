package com.aistudyhub.backend.repository;

import com.aistudyhub.backend.entity.LearningPathActivitySkill;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LearningPathActivitySkillRepository
        extends JpaRepository<LearningPathActivitySkill, Long> {
    List<LearningPathActivitySkill> findByActivity_IdOrderByCourseSkill_NameAsc(
            Long activityId
    );
}
