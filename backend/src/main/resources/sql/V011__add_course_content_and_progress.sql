CREATE TABLE IF NOT EXISTS course_modules (
    id BIGSERIAL PRIMARY KEY,
    course_id BIGINT NOT NULL,
    title VARCHAR(255) NOT NULL,
    description TEXT,
    position INTEGER NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_course_modules_course
        FOREIGN KEY (course_id) REFERENCES courses(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_course_modules_course_id
    ON course_modules(course_id);
CREATE INDEX IF NOT EXISTS idx_course_modules_order
    ON course_modules(course_id, position);

CREATE TABLE IF NOT EXISTS course_lessons (
    id BIGSERIAL PRIMARY KEY,
    module_id BIGINT NOT NULL,
    title VARCHAR(255) NOT NULL,
    description TEXT,
    content_type VARCHAR(30) NOT NULL,
    content_text TEXT,
    resource_url VARCHAR(2048),
    document_id BIGINT,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    position INTEGER NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_course_lessons_module
        FOREIGN KEY (module_id) REFERENCES course_modules(id) ON DELETE CASCADE,
    CONSTRAINT fk_course_lessons_document
        FOREIGN KEY (document_id) REFERENCES documents(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_course_lessons_module_id
    ON course_lessons(module_id);
CREATE INDEX IF NOT EXISTS idx_course_lessons_order
    ON course_lessons(module_id, position);
CREATE INDEX IF NOT EXISTS idx_course_lessons_status
    ON course_lessons(status);

CREATE TABLE IF NOT EXISTS lesson_progress (
    id BIGSERIAL PRIMARY KEY,
    lesson_id BIGINT NOT NULL,
    learner_id BIGINT NOT NULL,
    completed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_lesson_progress_lesson
        FOREIGN KEY (lesson_id) REFERENCES course_lessons(id) ON DELETE CASCADE,
    CONSTRAINT fk_lesson_progress_learner
        FOREIGN KEY (learner_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT uk_lesson_progress UNIQUE (lesson_id, learner_id)
);

CREATE INDEX IF NOT EXISTS idx_lesson_progress_lesson_id
    ON lesson_progress(lesson_id);
CREATE INDEX IF NOT EXISTS idx_lesson_progress_learner_id
    ON lesson_progress(learner_id);
