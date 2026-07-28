-- Reuse every teacher-approved skill of a document for all lessons that use
-- that same document inside the same course.
INSERT INTO course_skill_coverages (
    course_skill_id,
    lesson_id,
    document_id,
    created_at,
    updated_at
)
SELECT DISTINCT
    source_coverage.course_skill_id,
    target_lesson.id,
    target_lesson.document_id,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP
FROM course_skill_coverages source_coverage
JOIN course_skills skill
  ON skill.id = source_coverage.course_skill_id
JOIN course_lessons target_lesson
  ON target_lesson.document_id = source_coverage.document_id
JOIN course_modules target_module
  ON target_module.id = target_lesson.module_id
 AND target_module.course_id = skill.course_id
WHERE source_coverage.document_id IS NOT NULL
  AND skill.status = 'ACTIVE'
ON CONFLICT (course_skill_id, lesson_id) DO NOTHING;

-- Pending suggestions are also document-level extraction results. Copy them
-- to other lessons in the same course so the teacher can review each lesson
-- without another Gemini request.
INSERT INTO skill_suggestions (
    course_id,
    lesson_id,
    document_id,
    suggested_name,
    normalized_name,
    description,
    confidence_score,
    match_type,
    matched_course_skill_id,
    status,
    created_at,
    updated_at
)
SELECT DISTINCT ON (source.course_id, target_lesson.id, source.normalized_name)
    source.course_id,
    target_lesson.id,
    target_lesson.document_id,
    source.suggested_name,
    source.normalized_name,
    source.description,
    source.confidence_score,
    source.match_type,
    source.matched_course_skill_id,
    'PENDING',
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP
FROM skill_suggestions source
JOIN course_lessons target_lesson
  ON target_lesson.document_id = source.document_id
JOIN course_modules target_module
  ON target_module.id = target_lesson.module_id
 AND target_module.course_id = source.course_id
WHERE source.status = 'PENDING'
  AND source.document_id IS NOT NULL
  AND source.lesson_id <> target_lesson.id
  AND NOT EXISTS (
      SELECT 1
      FROM skill_suggestions existing
      WHERE existing.course_id = source.course_id
        AND existing.lesson_id = target_lesson.id
        AND existing.normalized_name = source.normalized_name
  )
ORDER BY
    source.course_id,
    target_lesson.id,
    source.normalized_name,
    source.created_at;
