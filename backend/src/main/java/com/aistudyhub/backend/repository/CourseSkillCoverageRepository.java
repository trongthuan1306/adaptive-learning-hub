package com.aistudyhub.backend.repository;

import com.aistudyhub.backend.entity.CourseSkillCoverage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CourseSkillCoverageRepository
        extends JpaRepository<CourseSkillCoverage, Long> {
    List<CourseSkillCoverage>
    findByCourseSkill_IdOrderByLesson_Module_PositionAscLesson_PositionAsc(
            Long courseSkillId
    );

    Optional<CourseSkillCoverage> findByCourseSkill_IdAndLesson_Id(
            Long courseSkillId,
            Long lessonId
    );

    List<CourseSkillCoverage>
    findByCourseSkill_Course_IdAndDocument_IdOrderByCreatedAtAsc(
            Long courseId,
            Long documentId
    );

    boolean existsByLesson_IdAndDocument_Id(Long lessonId, Long documentId);

    void deleteByCourseSkill_IdAndLesson_Id(Long courseSkillId, Long lessonId);

    List<CourseSkillCoverage> findByLesson_IdOrderByCreatedAtAsc(Long lessonId);

    List<CourseSkillCoverage>
    findByLesson_Module_IdOrderByLesson_PositionAscCreatedAtAsc(Long moduleId);
}
