CREATE TABLE IF NOT EXISTS course_learning_strategies (
    id BIGSERIAL PRIMARY KEY,
    course_id BIGINT NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    classification VARCHAR(30) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    objective TEXT NOT NULL,
    teaching_guidance TEXT NOT NULL,
    target_skill_count INTEGER NOT NULL,
    lesson_count INTEGER NOT NULL,
    difficulty VARCHAR(20) NOT NULL,
    review_ratio INTEGER NOT NULL,
    challenge_ratio INTEGER NOT NULL,
    mastery_target INTEGER NOT NULL,
    final_quiz_question_count INTEGER NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT uk_course_learning_strategy_group UNIQUE(course_id, classification),
    CONSTRAINT ck_strategy_classification CHECK (
        classification IN ('NEEDS_SUPPORT', 'AVERAGE', 'ADVANCED')
    ),
    CONSTRAINT ck_strategy_review_ratio CHECK (review_ratio BETWEEN 0 AND 100),
    CONSTRAINT ck_strategy_challenge_ratio CHECK (challenge_ratio BETWEEN 0 AND 100),
    CONSTRAINT ck_strategy_combined_ratio CHECK (
        review_ratio + challenge_ratio <= 100
    ),
    CONSTRAINT ck_strategy_mastery_target CHECK (mastery_target BETWEEN 0 AND 100)
);

CREATE INDEX IF NOT EXISTS idx_course_learning_strategies_course
    ON course_learning_strategies(course_id);

INSERT INTO course_learning_strategies (
    course_id,
    classification,
    display_name,
    objective,
    teaching_guidance,
    target_skill_count,
    lesson_count,
    difficulty,
    review_ratio,
    challenge_ratio,
    mastery_target,
    final_quiz_question_count,
    active,
    created_at,
    updated_at
)
SELECT
    course.id,
    defaults.classification,
    defaults.display_name,
    defaults.objective,
    defaults.teaching_guidance,
    defaults.target_skill_count,
    defaults.lesson_count,
    defaults.difficulty,
    defaults.review_ratio,
    defaults.challenge_ratio,
    defaults.mastery_target,
    defaults.final_quiz_question_count,
    TRUE,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP
FROM courses course
CROSS JOIN (
    VALUES
        (
            'NEEDS_SUPPORT',
            'Nhóm cần hỗ trợ',
            'Củng cố kiến thức nền, tạo cảm giác tiến bộ và giảm nguy cơ bỏ cuộc.',
            'Chia nhỏ nội dung, giải thích từng bước, ưu tiên skill yếu nhất và sử dụng bài tập tăng dần độ khó.',
            2, 3, 'EASY', 60, 10, 65, 5
        ),
        (
            'AVERAGE',
            'Nhóm trung bình',
            'Củng cố sự ổn định và tạo điểm bứt phá lên nhóm xuất sắc.',
            'Kết hợp ôn tập có chọn lọc với bài vận dụng, tập trung skill chưa vững và tăng dần tỷ lệ thử thách.',
            3, 4, 'MEDIUM', 35, 35, 80, 8
        ),
        (
            'ADVANCED',
            'Nhóm xuất sắc',
            'Duy trì hứng thú bằng nội dung nâng cao và thử thách có chiều sâu.',
            'Giảm nội dung lặp lại, ưu tiên skill nâng cao, bài toán mở, vận dụng tổng hợp và yêu cầu giải thích lập luận.',
            4, 5, 'HARD', 15, 70, 90, 10
        )
) AS defaults(
    classification,
    display_name,
    objective,
    teaching_guidance,
    target_skill_count,
    lesson_count,
    difficulty,
    review_ratio,
    challenge_ratio,
    mastery_target,
    final_quiz_question_count
)
ON CONFLICT (course_id, classification) DO NOTHING;
