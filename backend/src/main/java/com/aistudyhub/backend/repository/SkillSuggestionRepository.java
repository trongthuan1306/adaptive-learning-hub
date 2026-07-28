package com.aistudyhub.backend.repository;

import com.aistudyhub.backend.entity.SkillSuggestion;
import com.aistudyhub.backend.enums.SkillSuggestionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SkillSuggestionRepository extends JpaRepository<SkillSuggestion, Long> {
    List<SkillSuggestion> findByCourse_IdOrderByCreatedAtDesc(Long courseId);
    Optional<SkillSuggestion> findByCourse_IdAndDocument_IdAndNormalizedName(
            Long courseId,
            Long documentId,
            String normalizedName
    );
    Optional<SkillSuggestion> findByCourse_IdAndLesson_IdAndNormalizedName(
            Long courseId,
            Long lessonId,
            String normalizedName
    );
    List<SkillSuggestion> findByCourse_IdAndDocument_IdOrderByCreatedAtAsc(
            Long courseId,
            Long documentId
    );
    boolean existsByLesson_IdAndDocument_Id(Long lessonId, Long documentId);
    long countByCourse_IdAndStatus(Long courseId, SkillSuggestionStatus status);
}
