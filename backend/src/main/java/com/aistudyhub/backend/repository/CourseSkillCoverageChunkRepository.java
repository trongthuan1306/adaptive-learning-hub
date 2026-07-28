package com.aistudyhub.backend.repository;

import com.aistudyhub.backend.entity.CourseSkillCoverageChunk;
import com.aistudyhub.backend.entity.DocumentChunk;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface CourseSkillCoverageChunkRepository
        extends JpaRepository<CourseSkillCoverageChunk, Long> {

    List<CourseSkillCoverageChunk> findByCoverage_IdOrderByChunk_ChunkIndexAsc(
            Long coverageId
    );

    boolean existsByCoverage_IdAndChunk_Id(Long coverageId, Long chunkId);

    @Query("""
            select distinct evidence.chunk
            from CourseSkillCoverageChunk evidence
            where evidence.coverage.courseSkill.id in :skillIds
              and evidence.coverage.lesson.module.course.id = :courseId
            order by evidence.chunk.document.id, evidence.chunk.chunkIndex
            """)
    List<DocumentChunk> findEvidenceChunksForCourseSkills(
            @Param("courseId") Long courseId,
            @Param("skillIds") Collection<Long> skillIds
    );

    @Query("""
            select distinct evidence.chunk
            from CourseSkillCoverageChunk evidence
            where evidence.coverage.courseSkill.id in :skillIds
              and evidence.coverage.lesson.module.id = :moduleId
            order by evidence.chunk.document.id, evidence.chunk.chunkIndex
            """)
    List<DocumentChunk> findEvidenceChunksForModuleSkills(
            @Param("moduleId") Long moduleId,
            @Param("skillIds") Collection<Long> skillIds
    );
}
