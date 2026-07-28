ALTER TABLE quizzes ALTER COLUMN document_id DROP NOT NULL;
ALTER TABLE quizzes ADD COLUMN IF NOT EXISTS course_id BIGINT REFERENCES courses(id) ON DELETE CASCADE;
ALTER TABLE quizzes ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'DRAFT';
ALTER TABLE quizzes ADD COLUMN IF NOT EXISTS duration_minutes INTEGER NOT NULL DEFAULT 30;
ALTER TABLE quizzes ADD COLUMN IF NOT EXISTS passing_score INTEGER NOT NULL DEFAULT 60;
ALTER TABLE quizzes ADD COLUMN IF NOT EXISTS review_enabled BOOLEAN NOT NULL DEFAULT FALSE;
CREATE INDEX IF NOT EXISTS idx_quizzes_course_id ON quizzes(course_id);

ALTER TABLE quiz_questions ADD COLUMN IF NOT EXISTS course_skill_id BIGINT REFERENCES course_skills(id);
ALTER TABLE quiz_questions ADD COLUMN IF NOT EXISTS points INTEGER NOT NULL DEFAULT 1;

CREATE TABLE IF NOT EXISTS quiz_attempts (
    id BIGSERIAL PRIMARY KEY,
    quiz_id BIGINT NOT NULL REFERENCES quizzes(id) ON DELETE CASCADE,
    student_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    status VARCHAR(20) NOT NULL,
    started_at TIMESTAMP NOT NULL,
    submitted_at TIMESTAMP,
    duration_seconds INTEGER,
    score INTEGER,
    max_score INTEGER,
    percentage DOUBLE PRECISION,
    passed BOOLEAN
);
CREATE INDEX IF NOT EXISTS idx_quiz_attempt_quiz ON quiz_attempts(quiz_id);
CREATE INDEX IF NOT EXISTS idx_quiz_attempt_student ON quiz_attempts(student_id);

CREATE TABLE IF NOT EXISTS quiz_attempt_answers (
    id BIGSERIAL PRIMARY KEY,
    attempt_id BIGINT NOT NULL REFERENCES quiz_attempts(id) ON DELETE CASCADE,
    question_id BIGINT NOT NULL REFERENCES quiz_questions(id),
    selected_option_id BIGINT REFERENCES quiz_options(id),
    correct BOOLEAN NOT NULL,
    awarded_points INTEGER NOT NULL,
    CONSTRAINT uk_attempt_question UNIQUE(attempt_id, question_id)
);

CREATE TABLE IF NOT EXISTS student_skill_mastery (
    id BIGSERIAL PRIMARY KEY,
    student_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    course_skill_id BIGINT NOT NULL REFERENCES course_skills(id) ON DELETE CASCADE,
    mastery_score DOUBLE PRECISION NOT NULL,
    assessment_count INTEGER NOT NULL,
    correct_count INTEGER NOT NULL,
    incorrect_count INTEGER NOT NULL,
    last_assessed_at TIMESTAMP NOT NULL,
    CONSTRAINT uk_student_course_skill UNIQUE(student_id, course_skill_id)
);
