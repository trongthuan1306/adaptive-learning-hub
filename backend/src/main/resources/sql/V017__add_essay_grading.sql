ALTER TABLE quiz_questions
    ADD COLUMN IF NOT EXISTS reference_answer TEXT;

ALTER TABLE quiz_attempt_answers
    ADD COLUMN IF NOT EXISTS answer_text TEXT;
ALTER TABLE quiz_attempt_answers
    ALTER COLUMN correct DROP NOT NULL;
ALTER TABLE quiz_attempt_answers
    ALTER COLUMN awarded_points DROP NOT NULL;

CREATE TABLE IF NOT EXISTS essay_rubrics (
    id BIGSERIAL PRIMARY KEY,
    question_id BIGINT NOT NULL REFERENCES quiz_questions(id) ON DELETE CASCADE,
    version INTEGER NOT NULL,
    total_points INTEGER NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT uk_essay_rubric_question_version UNIQUE(question_id, version)
);

CREATE TABLE IF NOT EXISTS essay_rubric_criteria (
    id BIGSERIAL PRIMARY KEY,
    rubric_id BIGINT NOT NULL REFERENCES essay_rubrics(id) ON DELETE CASCADE,
    course_skill_id BIGINT NOT NULL REFERENCES course_skills(id),
    name VARCHAR(255) NOT NULL,
    description TEXT NOT NULL,
    max_points INTEGER NOT NULL,
    position INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_essay_criteria_rubric
    ON essay_rubric_criteria(rubric_id);
CREATE INDEX IF NOT EXISTS idx_essay_criteria_skill
    ON essay_rubric_criteria(course_skill_id);

CREATE TABLE IF NOT EXISTS essay_grading_results (
    id BIGSERIAL PRIMARY KEY,
    answer_id BIGINT NOT NULL REFERENCES quiz_attempt_answers(id) ON DELETE CASCADE,
    status VARCHAR(30) NOT NULL,
    ai_total_score DOUBLE PRECISION,
    final_total_score DOUBLE PRECISION,
    ai_overall_feedback TEXT,
    final_overall_feedback TEXT,
    ai_confidence DOUBLE PRECISION,
    model_name VARCHAR(120),
    prompt_version VARCHAR(30),
    raw_ai_response TEXT,
    error_message TEXT,
    graded_at TIMESTAMP,
    reviewed_by BIGINT REFERENCES users(id),
    reviewed_at TIMESTAMP,
    released_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT uk_essay_grading_answer UNIQUE(answer_id)
);

CREATE TABLE IF NOT EXISTS essay_criterion_grades (
    id BIGSERIAL PRIMARY KEY,
    grading_result_id BIGINT NOT NULL
        REFERENCES essay_grading_results(id) ON DELETE CASCADE,
    criterion_id BIGINT NOT NULL REFERENCES essay_rubric_criteria(id),
    ai_score DOUBLE PRECISION NOT NULL,
    final_score DOUBLE PRECISION NOT NULL,
    ai_reason TEXT NOT NULL,
    final_reason TEXT NOT NULL,
    ai_evidence TEXT,
    final_evidence TEXT,
    ai_improvement TEXT,
    final_improvement TEXT,
    ai_confidence DOUBLE PRECISION,
    teacher_note TEXT,
    edited BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT uk_essay_result_criterion
        UNIQUE(grading_result_id, criterion_id)
);

CREATE TABLE IF NOT EXISTS essay_grade_revisions (
    id BIGSERIAL PRIMARY KEY,
    grading_result_id BIGINT NOT NULL
        REFERENCES essay_grading_results(id) ON DELETE CASCADE,
    teacher_id BIGINT NOT NULL REFERENCES users(id),
    snapshot_before TEXT NOT NULL,
    snapshot_after TEXT NOT NULL,
    note TEXT,
    created_at TIMESTAMP NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_essay_grade_revisions_result
    ON essay_grade_revisions(grading_result_id, created_at);
