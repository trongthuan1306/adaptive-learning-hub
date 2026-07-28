package com.aistudyhub.backend.repository;
import com.aistudyhub.backend.entity.QuizAttempt;
import com.aistudyhub.backend.enums.QuizType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.*;
public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, Long> {
    List<QuizAttempt> findByQuiz_IdOrderBySubmittedAtDesc(Long quizId);
    List<QuizAttempt> findByQuiz_IdAndStudent_IdOrderByStartedAtDesc(
            Long quizId,
            Long studentId
    );
    List<QuizAttempt> findByQuiz_IdAndStudent_IdAndValidTrueOrderByStartedAtDesc(
            Long quizId,
            Long studentId
    );
    boolean existsByQuiz_IdAndStudent_IdAndValidTrue(Long quizId, Long studentId);
    List<QuizAttempt> findByStudent_IdAndQuiz_Course_IdOrderByStartedAtDesc(Long studentId, Long courseId);
    List<QuizAttempt> findByQuiz_Course_IdOrderBySubmittedAtDesc(Long courseId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<QuizAttempt>
    findFirstByStatusAndQuiz_QuizTypeAndValidTrueAndAiQueuedAtLessThanEqualOrderByAiQueuedAtAsc(
            String status,
            QuizType quizType,
            LocalDateTime now
    );

    List<QuizAttempt> findByStatusAndQuiz_QuizTypeAndAiStartedAtBefore(
            String status,
            QuizType quizType,
            LocalDateTime cutoff
    );
}
