ALTER TABLE skill_suggestions
    ADD COLUMN IF NOT EXISTS match_type VARCHAR(20) NOT NULL DEFAULT 'NEW';

ALTER TABLE skill_suggestions
    ADD COLUMN IF NOT EXISTS matched_course_skill_id BIGINT;

CREATE INDEX IF NOT EXISTS idx_skill_suggestions_matched_skill
    ON skill_suggestions(matched_course_skill_id);

ALTER TABLE skill_suggestions
    DROP CONSTRAINT IF EXISTS skill_suggestions_match_type_check;
ALTER TABLE skill_suggestions
    ADD CONSTRAINT skill_suggestions_match_type_check
        CHECK (match_type IN ('EXISTING', 'NEW'));

-- Normalize only the foreign key for matched_course_skill_id in case
-- Hibernate ddl-auto created it first with a generated name.
DO $$
DECLARE
    foreign_key RECORD;
    matched_column SMALLINT;
BEGIN
    SELECT attnum
      INTO matched_column
      FROM pg_attribute
     WHERE attrelid = 'skill_suggestions'::regclass
       AND attname = 'matched_course_skill_id';

    FOR foreign_key IN
        SELECT conname
          FROM pg_constraint
         WHERE conrelid = 'skill_suggestions'::regclass
           AND contype = 'f'
           AND conkey = ARRAY[matched_column]
    LOOP
        EXECUTE format(
            'ALTER TABLE skill_suggestions DROP CONSTRAINT %I',
            foreign_key.conname
        );
    END LOOP;
END $$;

ALTER TABLE skill_suggestions
    ADD CONSTRAINT fk_skill_suggestion_matched_skill
        FOREIGN KEY (matched_course_skill_id)
        REFERENCES course_skills(id)
        ON DELETE SET NULL;
