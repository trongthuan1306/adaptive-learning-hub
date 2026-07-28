CREATE TABLE IF NOT EXISTS student_course_classifications (
    id BIGSERIAL PRIMARY KEY,
    student_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    course_id BIGINT NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    classification VARCHAR(30) NOT NULL,
    overall_score DOUBLE PRECISION NOT NULL,
    mastery_average DOUBLE PRECISION NOT NULL,
    recent_quiz_average DOUBLE PRECISION NOT NULL,
    lesson_completion_percentage DOUBLE PRECISION NOT NULL,
    completed_quiz_count INTEGER NOT NULL,
    assessed_skill_count INTEGER NOT NULL,
    answered_question_count INTEGER NOT NULL,
    reason TEXT NOT NULL,
    classified_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT uk_student_course_classification UNIQUE(student_id, course_id)
);

CREATE INDEX IF NOT EXISTS idx_student_classification_course
    ON student_course_classifications(course_id);
CREATE INDEX IF NOT EXISTS idx_student_classification_group
    ON student_course_classifications(course_id, classification);

CREATE TABLE IF NOT EXISTS student_classification_history (
    id BIGSERIAL PRIMARY KEY,
    student_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    course_id BIGINT NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    previous_classification VARCHAR(30) NOT NULL,
    current_classification VARCHAR(30) NOT NULL,
    overall_score DOUBLE PRECISION NOT NULL,
    mastery_average DOUBLE PRECISION NOT NULL,
    recent_quiz_average DOUBLE PRECISION NOT NULL,
    lesson_completion_percentage DOUBLE PRECISION NOT NULL,
    reason TEXT NOT NULL,
    changed_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_classification_history_student_course
    ON student_classification_history(student_id, course_id, changed_at DESC);
CREATE INDEX IF NOT EXISTS idx_classification_history_course
    ON student_classification_history(course_id, current_classification);
