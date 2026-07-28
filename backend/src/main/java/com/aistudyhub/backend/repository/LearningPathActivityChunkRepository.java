package com.aistudyhub.backend.repository;

import com.aistudyhub.backend.entity.LearningPathActivityChunk;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LearningPathActivityChunkRepository
        extends JpaRepository<LearningPathActivityChunk, Long> {
    List<LearningPathActivityChunk> findByActivity_IdOrderByChunk_ChunkIndexAsc(
            Long activityId
    );
}
