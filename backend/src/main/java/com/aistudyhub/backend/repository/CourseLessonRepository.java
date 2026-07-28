package com.aistudyhub.backend.repository;

import com.aistudyhub.backend.entity.CourseLesson;
import com.aistudyhub.backend.enums.LessonStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface CourseLessonRepository extends JpaRepository<CourseLesson, Long> {
    List<CourseLesson> findByModule_IdOrderByPositionAsc(Long moduleId);
    List<CourseLesson> findByModule_IdAndStatusOrderByPositionAsc(
            Long moduleId,
            LessonStatus status
    );
    int countByModule_Id(Long moduleId);
    long countByModule_Course_IdAndStatus(Long courseId, LessonStatus status);
    List<CourseLesson> findByModule_Course_IdAndStatusOrderByModule_PositionAscPositionAsc(
            Long courseId,
            LessonStatus status
    );
    List<CourseLesson> findByIdIn(Collection<Long> ids);
    List<CourseLesson> findByDocument_Id(Long documentId);
}
