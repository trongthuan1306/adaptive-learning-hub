package com.aistudyhub.backend.repository;
import com.aistudyhub.backend.entity.EssayRubricCriterion;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface EssayRubricCriterionRepository extends JpaRepository<EssayRubricCriterion, Long> {
    List<EssayRubricCriterion> findByRubric_IdOrderByPositionAsc(Long rubricId);
}
