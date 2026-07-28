package com.aistudyhub.backend.repository;

import com.aistudyhub.backend.entity.LessonProgress;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface LessonProgressRepository extends JpaRepository<LessonProgress, Long> {
    Optional<LessonProgress> findByLesson_IdAndLearner_Id(Long lessonId, Long learnerId);
    List<LessonProgress> findByLearner_IdAndLesson_IdIn(
            Long learnerId,
            Collection<Long> lessonIds
    );
}
