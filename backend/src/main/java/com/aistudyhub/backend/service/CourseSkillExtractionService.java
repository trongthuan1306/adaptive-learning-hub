package com.aistudyhub.backend.service;

import com.aistudyhub.backend.entity.*;
import com.aistudyhub.backend.enums.CourseSkillStatus;
import com.aistudyhub.backend.enums.SkillSuggestionMatchType;
import com.aistudyhub.backend.enums.SkillSuggestionStatus;
import com.aistudyhub.backend.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class CourseSkillExtractionService {
    private final CourseLessonRepository lessonRepository;
    private final DocumentChunkRepository chunkRepository;
    private final CourseSkillRepository skillRepository;
    private final CourseSkillCoverageRepository coverageRepository;
    private final CourseSkillCoverageChunkRepository coverageChunkRepository;
    private final SkillSuggestionRepository suggestionRepository;
    private final SkillSuggestionChunkRepository suggestionChunkRepository;
    private final SkillExtractionStatusService statusService;
    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${ai.service.base-url}")
    private String aiServiceBaseUrl;

    @Async("documentProcessingExecutor")
    @Transactional
    public void extractForDocument(Long documentId) {
        List<CourseLesson> lessons = lessonRepository.findByDocument_Id(documentId);
        if (lessons.isEmpty()) {
            log.info("No course lesson uses document {}; skipping skill extraction", documentId);
            return;
        }
        List<DocumentChunk> chunks =
                chunkRepository.findByDocumentIdOrderByChunkIndexAsc(documentId);
        if (chunks.isEmpty()) {
            log.warn("Document {} has no extracted chunks; skill extraction skipped", documentId);
            lessons.forEach(lesson -> statusService.markFailed(
                    lesson.getId(),
                    "Processed document has no extracted chunks"
            ));
            return;
        }
        for (CourseLesson lesson : lessons) {
            if (hasExistingExtraction(lesson, documentId)) {
                log.info(
                        "Course-skill extraction already exists for lessonId={} documentId={}; skipping",
                        lesson.getId(),
                        documentId
                );
                statusService.markCompleted(lesson.getId());
                continue;
            }
            statusService.markProcessing(lesson.getId());
            if (reuseCourseDocumentSkills(lesson)) {
                statusService.markCompleted(lesson.getId());
                continue;
            }
            extractLessonSkills(lesson, chunks);
        }
    }

    @Async("documentProcessingExecutor")
    @Transactional
    public void extractForLesson(Long lessonId) {
        CourseLesson lesson = lessonRepository.findById(lessonId).orElse(null);
        if (lesson == null) {
            log.warn("Course lesson {} not found; skill extraction skipped", lessonId);
            return;
        }
        Document document = lesson.getDocument();
        if (document == null) {
            log.warn("Course lesson {} has no document; skill extraction skipped", lessonId);
            statusService.markFailed(lessonId, "Lesson has no document");
            return;
        }
        if (hasExistingExtraction(lesson, document.getId())) {
            log.info(
                    "Course-skill extraction already exists for lessonId={} documentId={}; skipping",
                    lessonId,
                    document.getId()
            );
            statusService.markCompleted(lessonId);
            return;
        }
        statusService.markProcessing(lessonId);
        if (reuseCourseDocumentSkills(lesson)) {
            statusService.markCompleted(lessonId);
            return;
        }
        List<DocumentChunk> chunks =
                chunkRepository.findByDocumentIdOrderByChunkIndexAsc(document.getId());
        if (chunks.isEmpty()) {
            log.warn(
                    "Document {} has no extracted chunks; lesson {} skill extraction skipped",
                    document.getId(),
                    lessonId
            );
            statusService.markFailed(
                    lessonId,
                    "Processed document has no extracted chunks"
            );
            return;
        }
        extractLessonSkills(lesson, chunks);
    }

    @SuppressWarnings("unchecked")
    private void extractLessonSkills(
            CourseLesson lesson,
            List<DocumentChunk> chunks
    ) {
        if (chunks.isEmpty()) return;
        Course course = lesson.getModule().getCourse();
        List<Map<String, Object>> existingSkills = skillRepository
                .findByCourse_IdAndStatusOrderByNameAsc(
                        course.getId(),
                        CourseSkillStatus.ACTIVE
                ).stream().map(skill -> {
                    Map<String, Object> value = new LinkedHashMap<>();
                    value.put("id", skill.getId());
                    value.put("name", skill.getName());
                    value.put("description", skill.getDescription());
                    return value;
                }).toList();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("courseTitle", course.getTitle());
        body.put("moduleTitle", lesson.getModule().getTitle());
        body.put("lessonTitle", lesson.getTitle());
        body.put("existingSkills", existingSkills);
        body.put("totalChunks", chunks.size());
        body.put("chunks", chunks.stream().map(this::requestChunk).toList());
        Map<Long, DocumentChunk> allowedChunks = chunks.stream()
                .collect(java.util.stream.Collectors.toMap(
                        DocumentChunk::getId,
                        chunk -> chunk,
                        (first, ignored) -> first,
                        LinkedHashMap::new
                ));

        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(
                    aiServiceBaseUrl + "/extract-course-skills",
                    new HttpEntity<>(body, jsonHeaders()),
                    Map.class
            );
            Object rawSkills = response.getBody() == null
                    ? null : response.getBody().get("skills");
            if (!(rawSkills instanceof List<?> skills)) {
                statusService.markFailed(
                        lesson.getId(),
                        "AI service returned an invalid skill response"
                );
                return;
            }
            for (Object item : skills) {
                if (item instanceof Map<?, ?> skill) {
                    saveSuggestion(lesson, skill, allowedChunks);
                }
            }
            statusService.markCompleted(lesson.getId());
        } catch (Exception exception) {
            log.error(
                    "Gemini skill extraction failed for lessonId={}: {}",
                    lesson.getId(), exception.getMessage()
            );
            statusService.markFailed(
                    lesson.getId(),
                    "Gemini skill extraction failed: " + exception.getMessage()
            );
        }
    }

    private boolean hasExistingExtraction(CourseLesson lesson, Long documentId) {
        return suggestionRepository.existsByLesson_IdAndDocument_Id(
                lesson.getId(),
                documentId
        ) || coverageRepository.existsByLesson_IdAndDocument_Id(
                lesson.getId(),
                documentId
        );
    }

    private boolean reuseCourseDocumentSkills(CourseLesson targetLesson) {
        Document document = targetLesson.getDocument();
        Course course = targetLesson.getModule().getCourse();
        Long courseId = course.getId();
        Long documentId = document.getId();

        List<CourseSkillCoverage> sourceCoverages = coverageRepository
                .findByCourseSkill_Course_IdAndDocument_IdOrderByCreatedAtAsc(
                        courseId,
                        documentId
                );
        List<SkillSuggestion> sourceSuggestions = suggestionRepository
                .findByCourse_IdAndDocument_IdOrderByCreatedAtAsc(
                        courseId,
                        documentId
                );
        if (sourceCoverages.isEmpty() && sourceSuggestions.isEmpty()) {
            return false;
        }

        Map<Long, CourseSkill> approvedSkills = new LinkedHashMap<>();
        Map<Long, List<CourseSkillCoverage>> sourceCoveragesBySkill =
                new LinkedHashMap<>();
        for (CourseSkillCoverage coverage : sourceCoverages) {
            CourseSkill skill = coverage.getCourseSkill();
            if (skill.getStatus() == CourseSkillStatus.ACTIVE) {
                approvedSkills.putIfAbsent(skill.getId(), skill);
                sourceCoveragesBySkill
                        .computeIfAbsent(skill.getId(), ignored -> new ArrayList<>())
                        .add(coverage);
            }
        }
        Map<Long, List<SkillSuggestion>> approvedSuggestionsBySkill =
                new LinkedHashMap<>();
        // Defensive recovery for historical approved suggestions whose coverage
        // may not have been backfilled.
        for (SkillSuggestion suggestion : sourceSuggestions) {
            if (suggestion.getStatus() != SkillSuggestionStatus.APPROVED) continue;
            CourseSkill skill = suggestion.getMatchedCourseSkill();
            if (skill == null) {
                skill = skillRepository
                        .findByCourse_IdAndNormalizedName(
                                courseId,
                                suggestion.getNormalizedName()
                        )
                        .orElse(null);
            }
            if (skill != null && skill.getStatus() == CourseSkillStatus.ACTIVE) {
                approvedSkills.putIfAbsent(skill.getId(), skill);
                approvedSuggestionsBySkill
                        .computeIfAbsent(skill.getId(), ignored -> new ArrayList<>())
                        .add(suggestion);
            }
        }

        int linkedCoverageCount = 0;
        for (CourseSkill skill : approvedSkills.values()) {
            Optional<CourseSkillCoverage> existingCoverage = coverageRepository
                    .findByCourseSkill_IdAndLesson_Id(
                            skill.getId(),
                            targetLesson.getId()
                    );
            CourseSkillCoverage targetCoverage;
            if (existingCoverage.isEmpty()) {
                CourseSkillCoverage created = CourseSkillCoverage.builder()
                        .courseSkill(skill)
                        .lesson(targetLesson)
                        .document(document)
                        .build();
                CourseSkillCoverage saved = coverageRepository.save(created);
                targetCoverage = saved == null ? created : saved;
                linkedCoverageCount++;
            } else {
                targetCoverage = existingCoverage.get();
            }
            for (CourseSkillCoverage sourceCoverage :
                    sourceCoveragesBySkill.getOrDefault(skill.getId(), List.of())) {
                copyCoverageEvidence(sourceCoverage, targetCoverage);
            }
            for (SkillSuggestion sourceSuggestion :
                    approvedSuggestionsBySkill.getOrDefault(skill.getId(), List.of())) {
                copySuggestionEvidenceToCoverage(sourceSuggestion, targetCoverage);
            }
        }

        int copiedSuggestionCount = 0;
        for (SkillSuggestion source : sourceSuggestions) {
            if (source.getStatus() != SkillSuggestionStatus.PENDING
                    || source.getLesson().getId().equals(targetLesson.getId())) {
                continue;
            }
            if (suggestionRepository
                    .findByCourse_IdAndLesson_IdAndNormalizedName(
                            courseId,
                            targetLesson.getId(),
                            source.getNormalizedName()
                    )
                    .isPresent()) {
                continue;
            }
            CourseSkill matchedSkill = source.getMatchedCourseSkill();
            if (matchedSkill == null) {
                matchedSkill = skillRepository
                        .findByCourse_IdAndNormalizedName(
                                courseId,
                                source.getNormalizedName()
                        )
                        .filter(skill -> skill.getStatus() == CourseSkillStatus.ACTIVE)
                        .orElse(null);
            }
            SkillSuggestion copy = SkillSuggestion.builder()
                    .course(course)
                    .lesson(targetLesson)
                    .document(document)
                    .suggestedName(matchedSkill == null
                            ? source.getSuggestedName()
                            : matchedSkill.getName())
                    .normalizedName(matchedSkill == null
                            ? source.getNormalizedName()
                            : matchedSkill.getNormalizedName())
                    .description(firstNonBlank(
                            source.getDescription(),
                            matchedSkill == null ? null : matchedSkill.getDescription()
                    ))
                    .confidenceScore(source.getConfidenceScore())
                    .matchType(matchedSkill == null
                            ? SkillSuggestionMatchType.NEW
                            : SkillSuggestionMatchType.EXISTING)
                    .matchedCourseSkill(matchedSkill)
                    .status(SkillSuggestionStatus.PENDING)
                    .build();
            SkillSuggestion saved = suggestionRepository.save(copy);
            copySuggestionEvidence(source, saved == null ? copy : saved);
            copiedSuggestionCount++;
        }

        log.info(
                "Reused course-document skills for lessonId={} documentId={}: "
                        + "linkedCoverages={} copiedPendingSuggestions={}; Gemini skipped",
                targetLesson.getId(),
                documentId,
                linkedCoverageCount,
                copiedSuggestionCount
        );
        return true;
    }

    private void saveSuggestion(
            CourseLesson lesson,
            Map<?, ?> value,
            Map<Long, DocumentChunk> allowedChunks
    ) {
        String name = Objects.toString(value.get("name"), "").trim();
        if (name.isEmpty() || name.length() > 255) return;
        List<DocumentChunk> evidenceChunks = resolveEvidenceChunks(
                value.get("evidenceChunkIds"),
                allowedChunks
        );
        if (evidenceChunks.isEmpty()) {
            log.warn(
                    "Discarding suggested skill '{}' for lessonId={} because it has "
                            + "no valid evidence chunk",
                    name,
                    lesson.getId()
            );
            return;
        }
        String normalized = name.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        Long courseId = lesson.getModule().getCourse().getId();

        CourseSkill matchedSkill = resolveMatchedSkill(courseId, value, normalized);
        SkillSuggestionMatchType matchType = matchedSkill == null
                ? SkillSuggestionMatchType.NEW
                : SkillSuggestionMatchType.EXISTING;
        if (matchedSkill != null) {
            name = matchedSkill.getName();
            normalized = matchedSkill.getNormalizedName();
        }

        Document document = lesson.getDocument();
        Optional<SkillSuggestion> existingSuggestion = suggestionRepository
                .findByCourse_IdAndLesson_IdAndNormalizedName(
                        courseId, lesson.getId(), normalized
                );
        if (existingSuggestion.isPresent()) {
            SkillSuggestion suggestion = existingSuggestion.get();
            if (suggestion.getStatus() == SkillSuggestionStatus.PENDING
                    && matchedSkill != null) {
                suggestion.setMatchType(SkillSuggestionMatchType.EXISTING);
                suggestion.setMatchedCourseSkill(matchedSkill);
                suggestion.setSuggestedName(matchedSkill.getName());
                suggestion.setDescription(firstNonBlank(
                        clean(Objects.toString(value.get("description"), null)),
                        matchedSkill.getDescription()
                ));
                SkillSuggestion saved = suggestionRepository.save(suggestion);
                replaceSuggestionEvidence(
                        saved == null ? suggestion : saved,
                        evidenceChunks
                );
            } else if (suggestion.getStatus() == SkillSuggestionStatus.PENDING) {
                replaceSuggestionEvidence(suggestion, evidenceChunks);
            }
            return;
        }
        double confidence = value.get("confidence") instanceof Number number
                ? Math.max(0, Math.min(1, number.doubleValue())) : 0.5;
        SkillSuggestion suggestion = SkillSuggestion.builder()
                .course(lesson.getModule().getCourse())
                .lesson(lesson).document(document)
                .suggestedName(name).normalizedName(normalized)
                .matchType(matchType)
                .matchedCourseSkill(matchedSkill)
                .description(firstNonBlank(
                        clean(Objects.toString(value.get("description"), null)),
                        matchedSkill == null ? null : matchedSkill.getDescription()
                ))
                .confidenceScore(confidence)
                .status(SkillSuggestionStatus.PENDING)
                .build();
        SkillSuggestion saved = suggestionRepository.save(suggestion);
        replaceSuggestionEvidence(saved == null ? suggestion : saved, evidenceChunks);
    }

    private CourseSkill resolveMatchedSkill(
            Long courseId,
            Map<?, ?> value,
            String normalizedName
    ) {
        String matchType = Objects.toString(value.get("matchType"), "");
        Object rawSkillId = value.get("existingSkillId");
        if ("EXISTING".equalsIgnoreCase(matchType) && rawSkillId instanceof Number number) {
            Optional<CourseSkill> byId = skillRepository.findById(number.longValue())
                    .filter(skill -> skill.getCourse().getId().equals(courseId))
                    .filter(skill -> skill.getStatus() == CourseSkillStatus.ACTIVE);
            if (byId.isPresent()) return byId.get();
        }
        return skillRepository
                .findByCourse_IdAndNormalizedName(courseId, normalizedName)
                .filter(skill -> skill.getStatus() == CourseSkillStatus.ACTIVE)
                .orElse(null);
    }

    private Map<String, Object> requestChunk(DocumentChunk chunk) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("chunkId", chunk.getId());
        value.put("chunkIndex", chunk.getChunkIndex());
        value.put("chunkText", chunk.getChunkText());
        value.put("textLength", chunk.getTextLength());
        return value;
    }

    private List<DocumentChunk> resolveEvidenceChunks(
            Object rawIds,
            Map<Long, DocumentChunk> allowedChunks
    ) {
        if (!(rawIds instanceof Collection<?> values)) return List.of();
        LinkedHashMap<Long, DocumentChunk> result = new LinkedHashMap<>();
        for (Object value : values) {
            if (!(value instanceof Number number)) continue;
            DocumentChunk chunk = allowedChunks.get(number.longValue());
            if (chunk != null) result.putIfAbsent(chunk.getId(), chunk);
        }
        return List.copyOf(result.values());
    }

    private void replaceSuggestionEvidence(
            SkillSuggestion suggestion,
            List<DocumentChunk> chunks
    ) {
        if (suggestion.getId() == null) return;
        suggestionChunkRepository.deleteBySuggestion_Id(suggestion.getId());
        suggestionChunkRepository.saveAll(chunks.stream()
                .map(chunk -> SkillSuggestionChunk.builder()
                        .suggestion(suggestion)
                        .chunk(chunk)
                        .build())
                .toList());
    }

    private void copySuggestionEvidence(
            SkillSuggestion source,
            SkillSuggestion target
    ) {
        if (source.getId() == null || target.getId() == null) return;
        List<DocumentChunk> chunks = suggestionChunkRepository
                .findBySuggestion_IdOrderByChunk_ChunkIndexAsc(source.getId())
                .stream()
                .map(SkillSuggestionChunk::getChunk)
                .toList();
        if (!chunks.isEmpty()) replaceSuggestionEvidence(target, chunks);
    }

    private void copyCoverageEvidence(
            CourseSkillCoverage source,
            CourseSkillCoverage target
    ) {
        if (source.getId() == null || target.getId() == null) return;
        for (CourseSkillCoverageChunk sourceEvidence : coverageChunkRepository
                .findByCoverage_IdOrderByChunk_ChunkIndexAsc(source.getId())) {
            linkCoverageEvidence(target, sourceEvidence.getChunk());
        }
    }

    private void copySuggestionEvidenceToCoverage(
            SkillSuggestion source,
            CourseSkillCoverage target
    ) {
        if (source.getId() == null || target.getId() == null) return;
        for (SkillSuggestionChunk sourceEvidence : suggestionChunkRepository
                .findBySuggestion_IdOrderByChunk_ChunkIndexAsc(source.getId())) {
            linkCoverageEvidence(target, sourceEvidence.getChunk());
        }
    }

    private void linkCoverageEvidence(
            CourseSkillCoverage coverage,
            DocumentChunk chunk
    ) {
        if (!coverageChunkRepository.existsByCoverage_IdAndChunk_Id(
                coverage.getId(),
                chunk.getId()
        )) {
            coverageChunkRepository.save(CourseSkillCoverageChunk.builder()
                    .coverage(coverage)
                    .chunk(chunk)
                    .build());
        }
    }

    private HttpHeaders jsonHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    private String clean(String value) {
        if (value == null) return null;
        String result = value.trim();
        return result.isEmpty() ? null : result;
    }

    private String firstNonBlank(String preferred, String fallback) {
        return preferred == null || preferred.isBlank() ? fallback : preferred;
    }
}
