package com.aistudyhub.backend.repository;

import com.aistudyhub.backend.entity.CourseModule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CourseModuleRepository extends JpaRepository<CourseModule, Long> {
    List<CourseModule> findByCourse_IdOrderByPositionAsc(Long courseId);
    int countByCourse_Id(Long courseId);
}
