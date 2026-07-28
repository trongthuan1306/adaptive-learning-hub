package com.aistudyhub.backend.repository;

import com.aistudyhub.backend.entity.StudentClassificationHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StudentClassificationHistoryRepository
        extends JpaRepository<StudentClassificationHistory, Long> {

    List<StudentClassificationHistory>
    findByStudent_IdAndCourse_IdOrderByChangedAtDesc(Long studentId, Long courseId);
}
