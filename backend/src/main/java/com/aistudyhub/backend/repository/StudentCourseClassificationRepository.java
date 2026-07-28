package com.aistudyhub.backend.repository;

import com.aistudyhub.backend.entity.StudentCourseClassification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;

public interface StudentCourseClassificationRepository
        extends JpaRepository<StudentCourseClassification, Long> {

    Optional<StudentCourseClassification> findByStudent_IdAndCourse_Id(
            Long studentId,
            Long courseId
    );

    List<StudentCourseClassification> findByCourse_Id(Long courseId);
}
