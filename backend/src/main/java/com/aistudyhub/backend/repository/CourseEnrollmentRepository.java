package com.aistudyhub.backend.repository;

import com.aistudyhub.backend.entity.CourseEnrollment;
import com.aistudyhub.backend.enums.EnrollmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CourseEnrollmentRepository extends JpaRepository<CourseEnrollment, Long> {

    Optional<CourseEnrollment> findByCourse_IdAndLearner_Id(Long courseId, Long learnerId);

    boolean existsByCourse_IdAndLearner_IdAndStatusNot(
            Long courseId,
            Long learnerId,
            EnrollmentStatus status
    );

    List<CourseEnrollment> findByCourse_IdAndStatusNotOrderByEnrolledAtAsc(
            Long courseId,
            EnrollmentStatus status
    );

    long countByCourse_IdAndStatusNot(Long courseId, EnrollmentStatus status);
}
