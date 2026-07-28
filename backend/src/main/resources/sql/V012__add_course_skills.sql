CREATE TABLE IF NOT EXISTS course_skills (
    id BIGSERIAL PRIMARY KEY,
    course_id BIGINT NOT NULL,
    name VARCHAR(255) NOT NULL,
    normalized_name VARCHAR(255) NOT NULL,
    description TEXT,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    source VARCHAR(30) NOT NULL,
    created_by BIGINT NOT NULL,
    approved_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_course_skills_course FOREIGN KEY (course_id)
        REFERENCES courses(id) ON DELETE CASCADE,
    CONSTRAINT fk_course_skills_creator FOREIGN KEY (created_by)
        REFERENCES users(id),
    CONSTRAINT uk_course_skill_name UNIQUE (course_id, normalized_name)
);

CREATE INDEX IF NOT EXISTS idx_course_skills_course
    ON course_skills(course_id);

CREATE TABLE IF NOT EXISTS skill_suggestions (
    id BIGSERIAL PRIMARY KEY,
    course_id BIGINT NOT NULL,
    lesson_id BIGINT NOT NULL,
    document_id BIGINT NOT NULL,
    suggested_name VARCHAR(255) NOT NULL,
    normalized_name VARCHAR(255) NOT NULL,
    description TEXT,
    confidence_score DOUBLE PRECISION NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    reviewed_by BIGINT,
    rejection_reason VARCHAR(255),
    reviewed_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_skill_suggestion_course FOREIGN KEY (course_id)
        REFERENCES courses(id) ON DELETE CASCADE,
    CONSTRAINT fk_skill_suggestion_lesson FOREIGN KEY (lesson_id)
        REFERENCES course_lessons(id) ON DELETE CASCADE,
    CONSTRAINT fk_skill_suggestion_document FOREIGN KEY (document_id)
        REFERENCES documents(id) ON DELETE CASCADE,
    CONSTRAINT fk_skill_suggestion_reviewer FOREIGN KEY (reviewed_by)
        REFERENCES users(id),
    CONSTRAINT uk_skill_suggestion_document_name
        UNIQUE (course_id, document_id, normalized_name)
);

CREATE INDEX IF NOT EXISTS idx_skill_suggestions_course
    ON skill_suggestions(course_id);
CREATE INDEX IF NOT EXISTS idx_skill_suggestions_status
    ON skill_suggestions(status);
