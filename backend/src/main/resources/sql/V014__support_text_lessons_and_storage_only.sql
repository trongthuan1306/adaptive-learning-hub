ALTER TABLE skill_suggestions ALTER COLUMN document_id DROP NOT NULL;
ALTER TABLE skill_suggestions DROP CONSTRAINT IF EXISTS uk_skill_suggestion_document_name;
ALTER TABLE skill_suggestions
    ADD CONSTRAINT uk_skill_suggestion_lesson_name
    UNIQUE (course_id, lesson_id, normalized_name);
