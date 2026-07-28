CREATE TABLE IF NOT EXISTS course_skill_coverages (
    id BIGSERIAL PRIMARY KEY,
    course_skill_id BIGINT NOT NULL,
    lesson_id BIGINT NOT NULL,
    document_id BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_skill_coverage_skill FOREIGN KEY (course_skill_id)
        REFERENCES course_skills(id) ON DELETE CASCADE,
    CONSTRAINT fk_skill_coverage_lesson FOREIGN KEY (lesson_id)
        REFERENCES course_lessons(id) ON DELETE CASCADE,
    CONSTRAINT fk_skill_coverage_document FOREIGN KEY (document_id)
        REFERENCES documents(id) ON DELETE SET NULL,
    CONSTRAINT uk_skill_coverage_skill_lesson
        UNIQUE (course_skill_id, lesson_id)
);

CREATE INDEX IF NOT EXISTS idx_skill_coverages_skill
    ON course_skill_coverages(course_skill_id);
CREATE INDEX IF NOT EXISTS idx_skill_coverages_lesson
    ON course_skill_coverages(lesson_id);
CREATE INDEX IF NOT EXISTS idx_skill_coverages_document
    ON course_skill_coverages(document_id);

-- Hibernate ddl-auto may create this table before this SQL is applied and use
-- generated foreign-key names without the desired delete actions. Normalize
-- those constraints so deleting a lesson/skill cannot leave orphan coverage.
DO $$
DECLARE
    foreign_key RECORD;
BEGIN
    FOR foreign_key IN
        SELECT conname
        FROM pg_constraint
        WHERE conrelid = 'course_skill_coverages'::regclass
          AND contype = 'f'
    LOOP
        EXECUTE format(
            'ALTER TABLE course_skill_coverages DROP CONSTRAINT %I',
            foreign_key.conname
        );
    END LOOP;
END $$;

ALTER TABLE course_skill_coverages
    ADD CONSTRAINT fk_skill_coverage_skill FOREIGN KEY (course_skill_id)
        REFERENCES course_skills(id) ON DELETE CASCADE,
    ADD CONSTRAINT fk_skill_coverage_lesson FOREIGN KEY (lesson_id)
        REFERENCES course_lessons(id) ON DELETE CASCADE,
    ADD CONSTRAINT fk_skill_coverage_document FOREIGN KEY (document_id)
        REFERENCES documents(id) ON DELETE SET NULL;

-- Preserve the source lesson for suggestions that were approved before this
-- junction table was introduced.
INSERT INTO course_skill_coverages (
    course_skill_id,
    lesson_id,
    document_id,
    created_at,
    updated_at
)
SELECT
    skill.id,
    suggestion.lesson_id,
    suggestion.document_id,
    COALESCE(suggestion.reviewed_at, suggestion.created_at, CURRENT_TIMESTAMP),
    COALESCE(suggestion.reviewed_at, suggestion.updated_at, CURRENT_TIMESTAMP)
FROM skill_suggestions suggestion
JOIN course_skills skill
  ON skill.course_id = suggestion.course_id
 AND skill.normalized_name = suggestion.normalized_name
WHERE suggestion.status = 'APPROVED'
ON CONFLICT (course_skill_id, lesson_id) DO NOTHING;
