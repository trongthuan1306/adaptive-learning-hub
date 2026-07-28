ALTER TABLE quizzes
    DROP CONSTRAINT IF EXISTS quizzes_quiz_type_check;

ALTER TABLE quizzes
    ADD CONSTRAINT quizzes_quiz_type_check
    CHECK (quiz_type IN ('MULTIPLE_CHOICE', 'ESSAY'));
