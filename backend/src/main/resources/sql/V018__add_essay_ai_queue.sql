ALTER TABLE quiz_attempts
    ADD COLUMN IF NOT EXISTS ai_retry_count INTEGER NOT NULL DEFAULT 0;
ALTER TABLE quiz_attempts
    ADD COLUMN IF NOT EXISTS ai_queued_at TIMESTAMP;
ALTER TABLE quiz_attempts
    ADD COLUMN IF NOT EXISTS ai_started_at TIMESTAMP;
ALTER TABLE quiz_attempts
    ADD COLUMN IF NOT EXISTS ai_finished_at TIMESTAMP;
ALTER TABLE quiz_attempts
    ADD COLUMN IF NOT EXISTS ai_error TEXT;

CREATE INDEX IF NOT EXISTS idx_quiz_attempt_ai_queue
    ON quiz_attempts(status, ai_queued_at);
