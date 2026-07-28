package com.aistudyhub.backend.repository;

import com.aistudyhub.backend.entity.LearningPathActivity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LearningPathActivityRepository
        extends JpaRepository<LearningPathActivity, Long> {
    List<LearningPathActivity> findByLearningPath_IdOrderByPositionAsc(Long pathId);
    void deleteByLearningPath_Id(Long pathId);
}
