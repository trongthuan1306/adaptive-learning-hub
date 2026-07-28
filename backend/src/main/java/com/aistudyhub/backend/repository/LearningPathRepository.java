package com.aistudyhub.backend.repository;

import com.aistudyhub.backend.entity.LearningPath;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.time.LocalDateTime;
import java.util.Collection;
import com.aistudyhub.backend.enums.LearningPathStatus;

public interface LearningPathRepository extends JpaRepository<LearningPath, Long> {
    List<LearningPath> findByCourse_IdOrderByCreatedAtDesc(Long courseId);
    List<LearningPath> findByCourse_IdAndStudent_IdOrderByCreatedAtDesc(
            Long courseId,
            Long studentId
    );

    List<LearningPath>
    findTop10ByAutoRegenerateTrueAndStatusInAndDueAtLessThanEqualAndNextPathGeneratedAtIsNullOrderByDueAtAsc(
            Collection<LearningPathStatus> statuses,
            LocalDateTime dueAt
    );

    boolean existsByPreviousPath_Id(Long previousPathId);
}
