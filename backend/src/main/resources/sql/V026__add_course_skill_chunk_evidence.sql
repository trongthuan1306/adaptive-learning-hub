CREATE TABLE IF NOT EXISTS skill_suggestion_chunks (
    id BIGSERIAL PRIMARY KEY,
    suggestion_id BIGINT NOT NULL,
    chunk_id BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_skill_suggestion_chunk_suggestion
        FOREIGN KEY (suggestion_id) REFERENCES skill_suggestions(id) ON DELETE CASCADE,
    CONSTRAINT fk_skill_suggestion_chunk_chunk
        FOREIGN KEY (chunk_id) REFERENCES document_chunks(id) ON DELETE CASCADE,
    CONSTRAINT uk_skill_suggestion_chunk UNIQUE (suggestion_id, chunk_id)
);

CREATE INDEX IF NOT EXISTS idx_skill_suggestion_chunks_suggestion
    ON skill_suggestion_chunks(suggestion_id);
CREATE INDEX IF NOT EXISTS idx_skill_suggestion_chunks_chunk
    ON skill_suggestion_chunks(chunk_id);

CREATE TABLE IF NOT EXISTS course_skill_coverage_chunks (
    id BIGSERIAL PRIMARY KEY,
    coverage_id BIGINT NOT NULL,
    chunk_id BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_skill_coverage_chunk_coverage
        FOREIGN KEY (coverage_id) REFERENCES course_skill_coverages(id) ON DELETE CASCADE,
    CONSTRAINT fk_skill_coverage_chunk_chunk
        FOREIGN KEY (chunk_id) REFERENCES document_chunks(id) ON DELETE CASCADE,
    CONSTRAINT uk_skill_coverage_chunk UNIQUE (coverage_id, chunk_id)
);

CREATE INDEX IF NOT EXISTS idx_skill_coverage_chunks_coverage
    ON course_skill_coverage_chunks(coverage_id);
CREATE INDEX IF NOT EXISTS idx_skill_coverage_chunks_chunk
    ON course_skill_coverage_chunks(chunk_id);
