package com.aistudyhub.backend.repository;

import com.aistudyhub.backend.entity.Quiz;
import com.aistudyhub.backend.enums.QuizType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface QuizRepository extends JpaRepository<Quiz, Long> {

    List<Quiz> findByUser_IdOrderByCreatedAtDesc(Long userId);

    List<Quiz> findByDocument_IdOrderByCreatedAtDesc(Long documentId);
    List<Quiz> findByCourse_IdOrderByCreatedAtDesc(Long courseId);
    List<Quiz> findByLearningPath_Id(Long learningPathId);
    List<Quiz> findByCourse_IdAndQuizTypeOrderByCreatedAtDesc(
            Long courseId,
            QuizType quizType
    );
}
