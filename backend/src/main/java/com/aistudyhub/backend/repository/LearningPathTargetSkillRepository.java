package com.aistudyhub.backend.repository;

import com.aistudyhub.backend.entity.LearningPathTargetSkill;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LearningPathTargetSkillRepository
        extends JpaRepository<LearningPathTargetSkill, Long> {
    List<LearningPathTargetSkill> findByLearningPath_IdOrderByIdAsc(Long pathId);
    void deleteByLearningPath_Id(Long pathId);
}
