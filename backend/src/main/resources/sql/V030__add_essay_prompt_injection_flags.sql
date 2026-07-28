ALTER TABLE essay_grading_results
    ADD COLUMN IF NOT EXISTS prompt_injection_detected BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE essay_grading_results
    ADD COLUMN IF NOT EXISTS prompt_injection_risk_level VARCHAR(20) NOT NULL DEFAULT 'NONE';
ALTER TABLE essay_grading_results
    ADD COLUMN IF NOT EXISTS prompt_injection_signals TEXT;

CREATE INDEX IF NOT EXISTS idx_essay_grading_prompt_injection
    ON essay_grading_results(prompt_injection_detected);
