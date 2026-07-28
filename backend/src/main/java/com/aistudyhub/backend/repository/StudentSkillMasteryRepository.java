package com.aistudyhub.backend.repository;
import com.aistudyhub.backend.entity.StudentSkillMastery;
import com.aistudyhub.backend.enums.CourseSkillStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface StudentSkillMasteryRepository extends JpaRepository<StudentSkillMastery, Long> {
    Optional<StudentSkillMastery> findByStudent_IdAndCourseSkill_Id(Long studentId, Long skillId);
    List<StudentSkillMastery> findByStudent_IdAndCourseSkill_Course_IdOrderByMasteryScoreAsc(Long studentId, Long courseId);
    List<StudentSkillMastery>
    findByStudent_IdAndCourseSkill_Course_IdAndCourseSkill_StatusOrderByMasteryScoreAsc(
            Long studentId,
            Long courseId,
            CourseSkillStatus status
    );
}
