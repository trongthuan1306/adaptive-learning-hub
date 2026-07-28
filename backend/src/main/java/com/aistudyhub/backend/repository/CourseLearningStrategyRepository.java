package com.aistudyhub.backend.repository;

import com.aistudyhub.backend.entity.CourseLearningStrategy;
import com.aistudyhub.backend.enums.StudentClassification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CourseLearningStrategyRepository
        extends JpaRepository<CourseLearningStrategy, Long> {

    List<CourseLearningStrategy> findByCourse_Id(Long courseId);

    Optional<CourseLearningStrategy> findByCourse_IdAndClassification(
            Long courseId,
            StudentClassification classification
    );
}
