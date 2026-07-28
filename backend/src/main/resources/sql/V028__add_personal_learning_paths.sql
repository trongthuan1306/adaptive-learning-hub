CREATE TABLE IF NOT EXISTS learning_paths (
    id BIGSERIAL PRIMARY KEY,
    course_id BIGINT NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    student_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    strategy_id BIGINT REFERENCES course_learning_strategies(id) ON DELETE SET NULL,
    module_id BIGINT REFERENCES course_modules(id) ON DELETE SET NULL,
    classification VARCHAR(30) NOT NULL,
    scope_type VARCHAR(20) NOT NULL,
    scope_title VARCHAR(255) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    title VARCHAR(255) NOT NULL,
    rationale TEXT NOT NULL,
    target_mastery INTEGER NOT NULL,
    review_ratio INTEGER NOT NULL,
    standard_ratio INTEGER NOT NULL,
    challenge_ratio INTEGER NOT NULL,
    difficulty VARCHAR(20) NOT NULL,
    final_quiz_enabled BOOLEAN NOT NULL,
    final_quiz_question_count INTEGER NOT NULL,
    final_essay_enabled BOOLEAN NOT NULL,
    final_essay_question_count INTEGER NOT NULL,
    due_at TIMESTAMP,
    auto_regenerate BOOLEAN NOT NULL DEFAULT FALSE,
    regeneration_interval_days INTEGER,
    previous_path_id BIGINT REFERENCES learning_paths(id) ON DELETE SET NULL,
    regeneration_attempted_at TIMESTAMP,
    next_path_generated_at TIMESTAMP,
    regeneration_error TEXT,
    published_by BIGINT REFERENCES users(id),
    published_at TIMESTAMP,
    completed_at TIMESTAMP,
    generated_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT ck_learning_path_scope CHECK (
        (scope_type = 'COURSE' AND module_id IS NULL)
        OR scope_type = 'MODULE'
    ),
    CONSTRAINT ck_learning_path_status CHECK (
        status IN ('DRAFT', 'PUBLISHED', 'IN_PROGRESS', 'COMPLETED', 'EXPIRED')
    ),
    CONSTRAINT ck_learning_path_regeneration CHECK (
        (NOT auto_regenerate)
        OR regeneration_interval_days BETWEEN 1 AND 365
    )
);

CREATE INDEX IF NOT EXISTS idx_learning_paths_course
    ON learning_paths(course_id);
CREATE INDEX IF NOT EXISTS idx_learning_paths_student
    ON learning_paths(student_id);
CREATE INDEX IF NOT EXISTS idx_learning_paths_status
    ON learning_paths(course_id, status);
CREATE INDEX IF NOT EXISTS idx_learning_paths_regeneration
    ON learning_paths(auto_regenerate, due_at, next_path_generated_at);

CREATE TABLE IF NOT EXISTS learning_path_target_skills (
    id BIGSERIAL PRIMARY KEY,
    learning_path_id BIGINT NOT NULL REFERENCES learning_paths(id) ON DELETE CASCADE,
    course_skill_id BIGINT NOT NULL REFERENCES course_skills(id),
    current_mastery DOUBLE PRECISION NOT NULL,
    target_mastery DOUBLE PRECISION NOT NULL,
    reason TEXT NOT NULL,
    CONSTRAINT uk_learning_path_target_skill
        UNIQUE (learning_path_id, course_skill_id)
);

CREATE TABLE IF NOT EXISTS learning_path_activities (
    id BIGSERIAL PRIMARY KEY,
    learning_path_id BIGINT NOT NULL REFERENCES learning_paths(id) ON DELETE CASCADE,
    position INTEGER NOT NULL,
    type VARCHAR(20) NOT NULL,
    title VARCHAR(255) NOT NULL,
    objective TEXT NOT NULL,
    instructions TEXT NOT NULL,
    completion_criteria TEXT NOT NULL,
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    completed_at TIMESTAMP,
    CONSTRAINT uk_learning_path_activity_position
        UNIQUE (learning_path_id, position),
    CONSTRAINT ck_learning_path_activity_type
        CHECK (type IN ('REVIEW', 'STANDARD', 'CHALLENGE'))
);

CREATE TABLE IF NOT EXISTS learning_path_activity_skills (
    id BIGSERIAL PRIMARY KEY,
    activity_id BIGINT NOT NULL
        REFERENCES learning_path_activities(id) ON DELETE CASCADE,
    course_skill_id BIGINT NOT NULL REFERENCES course_skills(id),
    CONSTRAINT uk_learning_path_activity_skill
        UNIQUE (activity_id, course_skill_id)
);

CREATE TABLE IF NOT EXISTS learning_path_activity_chunks (
    id BIGSERIAL PRIMARY KEY,
    activity_id BIGINT NOT NULL
        REFERENCES learning_path_activities(id) ON DELETE CASCADE,
    chunk_id BIGINT NOT NULL REFERENCES document_chunks(id),
    CONSTRAINT uk_learning_path_activity_chunk
        UNIQUE (activity_id, chunk_id)
);
