ALTER TABLE quiz_attempts
    ADD COLUMN IF NOT EXISTS valid BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE quiz_attempts
    ADD COLUMN IF NOT EXISTS invalidated_at TIMESTAMP;
ALTER TABLE quiz_attempts
    ADD COLUMN IF NOT EXISTS invalidated_by BIGINT REFERENCES users(id);

-- Existing installations may already contain multiple attempts. Keep only the
-- most recent one as the current attempt and preserve older rows for audit.
WITH ranked_attempts AS (
    SELECT id,
           ROW_NUMBER() OVER (
               PARTITION BY quiz_id, student_id
               ORDER BY started_at DESC, id DESC
           ) AS attempt_rank
    FROM quiz_attempts
    WHERE valid = TRUE
)
UPDATE quiz_attempts qa
SET valid = FALSE,
    status = 'INVALIDATED',
    invalidated_at = COALESCE(qa.invalidated_at, CURRENT_TIMESTAMP)
FROM ranked_attempts ranked
WHERE qa.id = ranked.id
  AND ranked.attempt_rank > 1;

CREATE INDEX IF NOT EXISTS idx_quiz_attempt_valid_student
    ON quiz_attempts(quiz_id, student_id, valid);

CREATE UNIQUE INDEX IF NOT EXISTS uq_quiz_attempt_one_valid_per_student
    ON quiz_attempts(quiz_id, student_id)
    WHERE valid = TRUE;
