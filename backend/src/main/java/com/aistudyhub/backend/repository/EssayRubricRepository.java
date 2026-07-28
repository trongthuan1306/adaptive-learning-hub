package com.aistudyhub.backend.repository;
import com.aistudyhub.backend.entity.EssayRubric;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface EssayRubricRepository extends JpaRepository<EssayRubric, Long> {
    Optional<EssayRubric> findByQuestion_IdAndActiveTrue(Long questionId);
}
