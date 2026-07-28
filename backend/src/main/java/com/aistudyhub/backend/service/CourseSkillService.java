package com.aistudyhub.backend.service;

import com.aistudyhub.backend.dto.request.CourseSkillRequest;
import com.aistudyhub.backend.dto.request.SkillSuggestionReviewRequest;
import com.aistudyhub.backend.dto.response.CourseSkillCoverageResponse;
import com.aistudyhub.backend.dto.response.CourseSkillResponse;
import com.aistudyhub.backend.dto.response.SkillSuggestionResponse;
import com.aistudyhub.backend.entity.*;
import com.aistudyhub.backend.enums.*;
import com.aistudyhub.backend.exception.ConflictException;
import com.aistudyhub.backend.exception.ForbiddenException;
import com.aistudyhub.backend.exception.NotFoundException;
import com.aistudyhub.backend.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CourseSkillService {
    private final CourseRepository courseRepository;
    private final CourseSkillRepository skillRepository;
    private final CourseSkillCoverageRepository coverageRepository;
    private final CourseSkillCoverageChunkRepository coverageChunkRepository;
    private final SkillSuggestionRepository suggestionRepository;
    private final SkillSuggestionChunkRepository suggestionChunkRepository;
    private final CourseLessonRepository lessonRepository;
    private final CurrentUserService currentUserService;

    @Transactional(readOnly = true)
    public List<CourseSkillResponse> getSkills(Long courseId) {
        User teacher = requireTeacher();
        findOwnedCourse(courseId, teacher);
        return skillRepository.findByCourse_IdOrderByNameAsc(courseId)
                .stream().map(this::toResponse).toList();
    }

    @Transactional
    public CourseSkillResponse createSkill(Long courseId, CourseSkillRequest request) {
        User teacher = requireTeacher();
        Course course = findOwnedCourse(courseId, teacher);
        String normalized = normalize(request.getName());
        if (skillRepository.findByCourse_IdAndNormalizedName(courseId, normalized).isPresent()) {
            throw new ConflictException("This skill already exists in the course");
        }
        CourseSkill skill = CourseSkill.builder()
                .course(course)
                .name(request.getName().trim())
                .normalizedName(normalized)
                .description(clean(request.getDescription()))
                .status(CourseSkillStatus.ACTIVE)
                .source(CourseSkillSource.TEACHER)
                .createdBy(teacher)
                .approvedAt(LocalDateTime.now())
                .build();
        skill = skillRepository.save(skill);
        syncCoverages(course, skill, request.getLessonIds());
        return toResponse(skill);
    }

    @Transactional
    public CourseSkillResponse updateSkill(
            Long courseId,
            Long skillId,
            CourseSkillRequest request
    ) {
        User teacher = requireTeacher();
        findOwnedCourse(courseId, teacher);
        CourseSkill skill = findSkill(courseId, skillId);
        String normalized = normalize(request.getName());
        skillRepository.findByCourse_IdAndNormalizedName(courseId, normalized)
                .filter(existing -> !existing.getId().equals(skillId))
                .ifPresent(existing -> {
                    throw new ConflictException("This skill already exists in the course");
                });
        skill.setName(request.getName().trim());
        skill.setNormalizedName(normalized);
        skill.setDescription(clean(request.getDescription()));
        skill = skillRepository.save(skill);
        if (request.getLessonIds() != null) {
            syncCoverages(skill.getCourse(), skill, request.getLessonIds());
        }
        return toResponse(skill);
    }

    @Transactional
    public void archiveSkill(Long courseId, Long skillId) {
        User teacher = requireTeacher();
        findOwnedCourse(courseId, teacher);
        CourseSkill skill = findSkill(courseId, skillId);
        skill.setStatus(CourseSkillStatus.ARCHIVED);
        skillRepository.save(skill);
    }

    @Transactional(readOnly = true)
    public List<SkillSuggestionResponse> getSuggestions(Long courseId) {
        User teacher = requireTeacher();
        findOwnedCourse(courseId, teacher);
        return suggestionRepository.findByCourse_IdOrderByCreatedAtDesc(courseId)
                .stream().map(this::toSuggestionResponse).toList();
    }

    @Transactional
    public CourseSkillResponse acceptSuggestion(
            Long courseId,
            Long suggestionId,
            SkillSuggestionReviewRequest request
    ) {
        User teacher = requireTeacher();
        Course course = findOwnedCourse(courseId, teacher);
        SkillSuggestion suggestion = findPendingSuggestion(courseId, suggestionId);
        String name = request.getName() == null || request.getName().isBlank()
                ? suggestion.getSuggestedName()
                : request.getName().trim();
        String normalized = normalize(name);
        CourseSkill skill;
        if (suggestion.getMatchType() == SkillSuggestionMatchType.EXISTING
                && suggestion.getMatchedCourseSkill() != null) {
            skill = suggestion.getMatchedCourseSkill();
            if (!skill.getCourse().getId().equals(courseId)
                    || skill.getStatus() != CourseSkillStatus.ACTIVE) {
                throw new ConflictException(
                        "The matched course skill is no longer available"
                );
            }
        } else {
            skill = skillRepository
                    .findByCourse_IdAndNormalizedName(courseId, normalized)
                    .orElseGet(() -> CourseSkill.builder()
                            .course(course)
                            .name(name)
                            .normalizedName(normalized)
                            .description(clean(
                                    request.getDescription() == null
                                            ? suggestion.getDescription()
                                            : request.getDescription()
                            ))
                            .status(CourseSkillStatus.ACTIVE)
                            .source(CourseSkillSource.AI_APPROVED)
                            .createdBy(teacher)
                            .approvedAt(LocalDateTime.now())
                            .build());
        }
        if (skill.getId() == null) skill = skillRepository.save(skill);
        CourseSkillCoverage coverage = linkCoverage(
                skill,
                suggestion.getLesson(),
                suggestion.getDocument()
        );
        copySuggestionEvidenceToCoverage(suggestion, coverage);
        suggestion.setStatus(SkillSuggestionStatus.APPROVED);
        suggestion.setReviewedBy(teacher);
        suggestion.setReviewedAt(LocalDateTime.now());
        suggestionRepository.save(suggestion);
        return toResponse(skill);
    }

    @Transactional
    public SkillSuggestionResponse rejectSuggestion(
            Long courseId,
            Long suggestionId,
            SkillSuggestionReviewRequest request
    ) {
        User teacher = requireTeacher();
        findOwnedCourse(courseId, teacher);
        SkillSuggestion suggestion = findPendingSuggestion(courseId, suggestionId);
        suggestion.setStatus(SkillSuggestionStatus.REJECTED);
        suggestion.setRejectionReason(clean(request.getReason()));
        suggestion.setReviewedBy(teacher);
        suggestion.setReviewedAt(LocalDateTime.now());
        return toSuggestionResponse(suggestionRepository.save(suggestion));
    }

    private SkillSuggestion findPendingSuggestion(Long courseId, Long suggestionId) {
        SkillSuggestion suggestion = suggestionRepository.findById(suggestionId)
                .orElseThrow(() -> new NotFoundException("Skill suggestion not found"));
        if (!suggestion.getCourse().getId().equals(courseId)) {
            throw new NotFoundException("Skill suggestion not found");
        }
        if (suggestion.getStatus() != SkillSuggestionStatus.PENDING) {
            throw new ConflictException("Skill suggestion has already been reviewed");
        }
        return suggestion;
    }

    private CourseSkill findSkill(Long courseId, Long skillId) {
        CourseSkill skill = skillRepository.findById(skillId)
                .orElseThrow(() -> new NotFoundException("Course skill not found"));
        if (!skill.getCourse().getId().equals(courseId)) {
            throw new NotFoundException("Course skill not found");
        }
        return skill;
    }

    private Course findOwnedCourse(Long courseId, User teacher) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new NotFoundException("Course not found"));
        if (!course.getTeacher().getId().equals(teacher.getId())) {
            throw new ForbiddenException("You do not own this course");
        }
        return course;
    }

    private User requireTeacher() {
        User user = currentUserService.getCurrentUser();
        if (user.getRole() != UserRole.TEACHER) {
            throw new ForbiddenException("Teacher role is required");
        }
        return user;
    }

    private CourseSkillResponse toResponse(CourseSkill skill) {
        return CourseSkillResponse.builder()
                .id(skill.getId()).courseId(skill.getCourse().getId())
                .name(skill.getName()).description(skill.getDescription())
                .status(skill.getStatus()).source(skill.getSource())
                .coverages(coverageRepository
                        .findByCourseSkill_IdOrderByLesson_Module_PositionAscLesson_PositionAsc(
                                skill.getId()
                        )
                        .stream()
                        .map(this::toCoverageResponse)
                        .toList())
                .createdAt(skill.getCreatedAt()).updatedAt(skill.getUpdatedAt())
                .build();
    }

    private CourseSkillCoverageResponse toCoverageResponse(
            CourseSkillCoverage coverage
    ) {
        CourseLesson lesson = coverage.getLesson();
        CourseModule module = lesson.getModule();
        Document document = coverage.getDocument();
        return CourseSkillCoverageResponse.builder()
                .lessonId(lesson.getId())
                .lessonTitle(lesson.getTitle())
                .moduleId(module.getId())
                .moduleTitle(module.getTitle())
                .documentId(document == null ? null : document.getId())
                .documentTitle(document == null ? null : document.getTitle())
                .build();
    }

    private void syncCoverages(
            Course course,
            CourseSkill skill,
            List<Long> requestedLessonIds
    ) {
        Set<Long> lessonIds = requestedLessonIds == null
                ? Set.of()
                : requestedLessonIds.stream()
                        .collect(Collectors.toCollection(LinkedHashSet::new));
        List<CourseLesson> lessons = lessonIds.isEmpty()
                ? List.of()
                : lessonRepository.findByIdIn(lessonIds);
        if (lessons.size() != lessonIds.size()
                || lessons.stream().anyMatch(lesson ->
                        !lesson.getModule().getCourse().getId().equals(course.getId()))) {
            throw new NotFoundException("One or more lessons do not belong to this course");
        }

        Map<Long, CourseLesson> lessonsById = lessons.stream()
                .collect(Collectors.toMap(CourseLesson::getId, Function.identity()));
        for (Long lessonId : lessonIds) {
            CourseLesson lesson = lessonsById.get(lessonId);
            linkCoverage(skill, lesson, lesson.getDocument());
        }

        List<CourseSkillCoverage> removedCoverages = coverageRepository
                .findByCourseSkill_IdOrderByLesson_Module_PositionAscLesson_PositionAsc(
                        skill.getId()
                )
                .stream()
                .filter(coverage -> !lessonIds.contains(coverage.getLesson().getId()))
                .toList();
        if (!removedCoverages.isEmpty()) {
            coverageRepository.deleteAll(removedCoverages);
        }
    }

    private CourseSkillCoverage linkCoverage(
            CourseSkill skill,
            CourseLesson lesson,
            Document document
    ) {
        if (!skill.getCourse().getId()
                .equals(lesson.getModule().getCourse().getId())) {
            throw new ConflictException("Skill and lesson must belong to the same course");
        }
        CourseSkillCoverage coverage = coverageRepository
                .findByCourseSkill_IdAndLesson_Id(skill.getId(), lesson.getId())
                .orElseGet(() -> CourseSkillCoverage.builder()
                        .courseSkill(skill)
                        .lesson(lesson)
                        .build());
        coverage.setDocument(document);
        CourseSkillCoverage saved = coverageRepository.save(coverage);
        return saved == null ? coverage : saved;
    }

    private void copySuggestionEvidenceToCoverage(
            SkillSuggestion suggestion,
            CourseSkillCoverage coverage
    ) {
        if (suggestion.getId() == null || coverage.getId() == null) return;
        for (SkillSuggestionChunk evidence : suggestionChunkRepository
                .findBySuggestion_IdOrderByChunk_ChunkIndexAsc(suggestion.getId())) {
            DocumentChunk chunk = evidence.getChunk();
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
    }

    private SkillSuggestionResponse toSuggestionResponse(SkillSuggestion suggestion) {
        return SkillSuggestionResponse.builder()
                .id(suggestion.getId()).courseId(suggestion.getCourse().getId())
                .lessonId(suggestion.getLesson().getId())
                .lessonTitle(suggestion.getLesson().getTitle())
                .documentId(suggestion.getDocument() == null
                        ? null : suggestion.getDocument().getId())
                .documentTitle(suggestion.getDocument() == null
                        ? "Teacher-authored text" : suggestion.getDocument().getTitle())
                .suggestedName(suggestion.getSuggestedName())
                .description(suggestion.getDescription())
                .confidenceScore(suggestion.getConfidenceScore())
                .matchType(suggestion.getMatchType())
                .matchedCourseSkillId(suggestion.getMatchedCourseSkill() == null
                        ? null : suggestion.getMatchedCourseSkill().getId())
                .matchedCourseSkillName(suggestion.getMatchedCourseSkill() == null
                        ? null : suggestion.getMatchedCourseSkill().getName())
                .status(suggestion.getStatus())
                .rejectionReason(suggestion.getRejectionReason())
                .reviewedAt(suggestion.getReviewedAt())
                .createdAt(suggestion.getCreatedAt()).build();
    }

    private String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private String clean(String value) {
        if (value == null) return null;
        String cleaned = value.trim();
        return cleaned.isEmpty() ? null : cleaned;
    }
}
