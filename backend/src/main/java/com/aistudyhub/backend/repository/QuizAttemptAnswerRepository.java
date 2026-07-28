package com.aistudyhub.backend.repository;
import com.aistudyhub.backend.entity.QuizAttemptAnswer;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
public interface QuizAttemptAnswerRepository extends JpaRepository<QuizAttemptAnswer, Long> {
    List<QuizAttemptAnswer> findByAttempt_Id(Long attemptId);

    @Query("""
            select answer
            from QuizAttemptAnswer answer
            where answer.attempt.student.id = :studentId
              and answer.attempt.quiz.course.id = :courseId
              and answer.attempt.valid = true
              and answer.correct = false
            order by answer.attempt.submittedAt desc, answer.id desc
            """)
    List<QuizAttemptAnswer> findRecentIncorrectAnswers(
            @Param("studentId") Long studentId,
            @Param("courseId") Long courseId,
            Pageable pageable
    );
}
