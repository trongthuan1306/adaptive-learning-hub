package com.aistudyhub.backend.repository;

import com.aistudyhub.backend.entity.Course;
import com.aistudyhub.backend.enums.CourseStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CourseRepository extends JpaRepository<Course, Long> {

    List<Course> findByTeacher_IdOrderByCreatedAtDesc(Long teacherId);

    @Query("""
            select c
            from Course c
            where c.status = :status
              and not exists (
                  select ce.id
                  from CourseEnrollment ce
                  where ce.course = c
                    and ce.learner.id = :learnerId
                    and ce.status <> com.aistudyhub.backend.enums.EnrollmentStatus.REMOVED
              )
            order by c.createdAt desc
            """)
    List<Course> findAvailableForLearner(
            @Param("learnerId") Long learnerId,
            @Param("status") CourseStatus status
    );

    @Query("""
            select ce.course
            from CourseEnrollment ce
            where ce.learner.id = :learnerId
              and ce.status <> com.aistudyhub.backend.enums.EnrollmentStatus.REMOVED
            order by ce.enrolledAt desc
            """)
    List<Course> findEnrolledCourses(@Param("learnerId") Long learnerId);
}
