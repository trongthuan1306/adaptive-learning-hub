package com.aistudyhub.backend.repository;

import com.aistudyhub.backend.entity.SkillSuggestionChunk;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SkillSuggestionChunkRepository
        extends JpaRepository<SkillSuggestionChunk, Long> {

    List<SkillSuggestionChunk> findBySuggestion_IdOrderByChunk_ChunkIndexAsc(
            Long suggestionId
    );

    void deleteBySuggestion_Id(Long suggestionId);
}
