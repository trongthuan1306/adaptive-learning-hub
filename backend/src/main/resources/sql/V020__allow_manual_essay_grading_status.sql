ALTER TABLE essay_grading_results
    DROP CONSTRAINT IF EXISTS essay_grading_results_status_check;

ALTER TABLE essay_grading_results
    ADD CONSTRAINT essay_grading_results_status_check
    CHECK (
        status IN (
            'PENDING_AI',
            'AI_GRADED',
            'AI_FAILED',
            'MANUAL_GRADING',
            'TEACHER_EDITED',
            'APPROVED',
            'RELEASED'
        )
    );
