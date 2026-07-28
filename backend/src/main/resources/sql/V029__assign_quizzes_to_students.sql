ALTER TABLE quizzes
    ADD COLUMN IF NOT EXISTS assigned_student_id BIGINT REFERENCES users(id) ON DELETE CASCADE;
ALTER TABLE quizzes
    ADD COLUMN IF NOT EXISTS learning_path_id BIGINT REFERENCES learning_paths(id) ON DELETE CASCADE;

CREATE INDEX IF NOT EXISTS idx_quizzes_assigned_student
    ON quizzes(assigned_student_id);
CREATE INDEX IF NOT EXISTS idx_quizzes_learning_path
    ON quizzes(learning_path_id);
