package com.aistudyhub.backend.repository;
import com.aistudyhub.backend.entity.EssayCriterionGrade;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
public interface EssayCriterionGradeRepository extends JpaRepository<EssayCriterionGrade, Long> {
    List<EssayCriterionGrade> findByGradingResult_IdOrderByCriterion_PositionAsc(Long resultId);

    @Modifying(flushAutomatically = true)
    @Query("delete from EssayCriterionGrade grade where grade.gradingResult.id = :resultId")
    void deleteByGradingResult_Id(@Param("resultId") Long resultId);
}
