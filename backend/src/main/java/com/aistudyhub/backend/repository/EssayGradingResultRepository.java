package com.aistudyhub.backend.repository;
import com.aistudyhub.backend.entity.EssayGradingResult;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.List;
public interface EssayGradingResultRepository extends JpaRepository<EssayGradingResult, Long> {
    Optional<EssayGradingResult> findByAnswer_Id(Long answerId);
    List<EssayGradingResult>
    findByAnswer_Attempt_Quiz_Course_IdAndPromptInjectionDetectedTrue(Long courseId);
}
