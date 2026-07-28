ALTER TABLE course_learning_strategies
    ADD COLUMN IF NOT EXISTS final_quiz_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS final_essay_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS final_essay_question_count INTEGER NOT NULL DEFAULT 0;

ALTER TABLE course_learning_strategies
    DROP CONSTRAINT IF EXISTS ck_strategy_final_assessment;
ALTER TABLE course_learning_strategies
    ADD CONSTRAINT ck_strategy_final_assessment CHECK (
        (final_quiz_enabled OR final_essay_enabled)
        AND (NOT final_quiz_enabled OR final_quiz_question_count BETWEEN 1 AND 50)
        AND (NOT final_essay_enabled OR final_essay_question_count BETWEEN 1 AND 20)
    );
