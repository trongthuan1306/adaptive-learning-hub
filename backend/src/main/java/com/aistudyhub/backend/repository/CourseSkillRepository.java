package com.aistudyhub.backend.repository;

import com.aistudyhub.backend.entity.CourseSkill;
import com.aistudyhub.backend.enums.CourseSkillStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CourseSkillRepository extends JpaRepository<CourseSkill, Long> {
    List<CourseSkill> findByCourse_IdOrderByNameAsc(Long courseId);
    List<CourseSkill> findByCourse_IdAndStatusOrderByNameAsc(
            Long courseId,
            CourseSkillStatus status
    );
    Optional<CourseSkill> findByCourse_IdAndNormalizedName(
            Long courseId,
            String normalizedName
    );
}
