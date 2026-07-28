ALTER TABLE course_lessons
    ADD COLUMN IF NOT EXISTS skill_extraction_status VARCHAR(30)
        NOT NULL DEFAULT 'NOT_STARTED',
    ADD COLUMN IF NOT EXISTS skill_extraction_error TEXT,
    ADD COLUMN IF NOT EXISTS skill_extraction_attempted_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS skill_extraction_completed_at TIMESTAMP;

ALTER TABLE course_lessons
    DROP CONSTRAINT IF EXISTS course_lessons_skill_extraction_status_check;
ALTER TABLE course_lessons
    ADD CONSTRAINT course_lessons_skill_extraction_status_check
        CHECK (
            skill_extraction_status IN (
                'NOT_STARTED',
                'PENDING',
                'PROCESSING',
                'COMPLETED',
                'FAILED'
            )
        );

UPDATE course_lessons lesson
SET skill_extraction_status = 'COMPLETED',
    skill_extraction_completed_at = COALESCE(
        lesson.skill_extraction_completed_at,
        CURRENT_TIMESTAMP
    ),
    skill_extraction_error = NULL
WHERE EXISTS (
    SELECT 1
    FROM course_skill_coverages coverage
    WHERE coverage.lesson_id = lesson.id
)
OR EXISTS (
    SELECT 1
    FROM skill_suggestions suggestion
    WHERE suggestion.lesson_id = lesson.id
);
