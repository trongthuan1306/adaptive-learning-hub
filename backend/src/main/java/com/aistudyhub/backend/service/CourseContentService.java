package com.aistudyhub.backend.service;

import com.aistudyhub.backend.dto.request.*;
import com.aistudyhub.backend.dto.response.CourseLessonResponse;
import com.aistudyhub.backend.dto.response.CourseModuleResponse;
import com.aistudyhub.backend.dto.response.CourseProgressResponse;
import com.aistudyhub.backend.entity.*;
import com.aistudyhub.backend.enums.*;
import com.aistudyhub.backend.exception.ConflictException;
import com.aistudyhub.backend.exception.ForbiddenException;
import com.aistudyhub.backend.exception.NotFoundException;
import com.aistudyhub.backend.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CourseContentService {

    private final CourseRepository courseRepository;
    private final CourseEnrollmentRepository enrollmentRepository;
    private final CourseModuleRepository moduleRepository;
    private final CourseLessonRepository lessonRepository;
    private final LessonProgressRepository progressRepository;
    private final DocumentRepository documentRepository;
    private final CurrentUserService currentUserService;
    private final CourseSkillExtractionService skillExtractionService;

    @Transactional
    public CourseModuleResponse createModule(Long courseId, CourseModuleRequest request) {
        User teacher = requireTeacher();
        Course course = findOwnedCourse(courseId, teacher);
        CourseModule module = CourseModule.builder()
                .course(course)
                .title(request.getTitle().trim())
                .description(normalizeNullable(request.getDescription()))
                .position(moduleRepository.countByCourse_Id(courseId) + 1)
                .build();
        return toModuleResponse(moduleRepository.save(module), List.of(), Map.of());
    }

    @Transactional
    public CourseModuleResponse updateModule(
            Long courseId,
            Long moduleId,
            CourseModuleRequest request
    ) {
        User teacher = requireTeacher();
        CourseModule module = findOwnedModule(courseId, moduleId, teacher);
        module.setTitle(request.getTitle().trim());
        module.setDescription(normalizeNullable(request.getDescription()));
        return toModuleResponse(
                moduleRepository.save(module),
                lessonRepository.findByModule_IdOrderByPositionAsc(moduleId),
                Map.of()
        );
    }

    @Transactional
    public void deleteModule(Long courseId, Long moduleId) {
        User teacher = requireTeacher();
        CourseModule module = findOwnedModule(courseId, moduleId, teacher);
        moduleRepository.delete(module);
        moduleRepository.flush();
        normalizeModulePositions(courseId);
    }

    @Transactional
    public List<CourseModuleResponse> moveModule(
            Long courseId,
            Long moduleId,
            PositionUpdateRequest request
    ) {
        User teacher = requireTeacher();
        findOwnedModule(courseId, moduleId, teacher);
        List<CourseModule> modules = moduleRepository.findByCourse_IdOrderByPositionAsc(courseId);
        CourseModule target = modules.stream()
                .filter(module -> module.getId().equals(moduleId))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Course module not found"));
        modules.remove(target);
        int destination = Math.min(request.getPosition(), modules.size() + 1) - 1;
        modules.add(destination, target);
        saveModuleOrder(modules);
        return buildContent(courseId, teacher);
    }

    @Transactional
    public CourseLessonResponse createLesson(
            Long courseId,
            Long moduleId,
            CourseLessonRequest request
    ) {
        User teacher = requireTeacher();
        CourseModule module = findOwnedModule(courseId, moduleId, teacher);
        CourseLesson lesson = CourseLesson.builder()
                .module(module)
                .position(lessonRepository.countByModule_Id(moduleId) + 1)
                .status(LessonStatus.DRAFT)
                .build();
        applyLessonRequest(lesson, request, teacher);
        CourseLesson saved = lessonRepository.save(lesson);
        scheduleSkillExtraction(saved);
        return toLessonResponse(saved, null);
    }

    @Transactional
    public CourseLessonResponse updateLesson(
            Long courseId,
            Long moduleId,
            Long lessonId,
            CourseLessonRequest request
    ) {
        User teacher = requireTeacher();
        CourseLesson lesson = findOwnedLesson(courseId, moduleId, lessonId, teacher);
        applyLessonRequest(lesson, request, teacher);
        CourseLesson saved = lessonRepository.save(lesson);
        scheduleSkillExtraction(saved);
        return toLessonResponse(saved, null);
    }

    @Transactional
    public CourseLessonResponse updateLessonStatus(
            Long courseId,
            Long moduleId,
            Long lessonId,
            LessonStatusUpdateRequest request
    ) {
        User teacher = requireTeacher();
        CourseLesson lesson = findOwnedLesson(courseId, moduleId, lessonId, teacher);
        if (request.getStatus() == LessonStatus.PUBLISHED) {
            validateLessonContent(lesson);
        }
        lesson.setStatus(request.getStatus());
        return toLessonResponse(lessonRepository.save(lesson), null);
    }

    @Transactional
    public CourseLessonResponse retrySkillExtraction(
            Long courseId,
            Long moduleId,
            Long lessonId
    ) {
        User teacher = requireTeacher();
        CourseLesson lesson = findOwnedLesson(courseId, moduleId, lessonId, teacher);
        if (lesson.getSkillExtractionStatus() != SkillExtractionStatus.FAILED) {
            throw new ConflictException(
                    "Skill extraction can only be retried after a failure"
            );
        }
        Document document = lesson.getDocument();
        if (document == null
                || document.getProcessStatus() != DocumentProcessStatus.PROCESSED) {
            throw new ConflictException(
                    "The lesson document must be processed before retrying"
            );
        }
        lesson.setSkillExtractionStatus(SkillExtractionStatus.PENDING);
        lesson.setSkillExtractionError(null);
        lesson.setSkillExtractionCompletedAt(null);
        CourseLesson saved = lessonRepository.save(lesson);
        runAfterCommit(() -> skillExtractionService.extractForLesson(lessonId));
        return toLessonResponse(saved, null);
    }

    @Transactional
    public void deleteLesson(Long courseId, Long moduleId, Long lessonId) {
        User teacher = requireTeacher();
        CourseLesson lesson = findOwnedLesson(courseId, moduleId, lessonId, teacher);
        lessonRepository.delete(lesson);
        lessonRepository.flush();
        normalizeLessonPositions(moduleId);
    }

    @Transactional
    public CourseModuleResponse moveLesson(
            Long courseId,
            Long moduleId,
            Long lessonId,
            PositionUpdateRequest request
    ) {
        User teacher = requireTeacher();
        CourseModule module = findOwnedModule(courseId, moduleId, teacher);
        findOwnedLesson(courseId, moduleId, lessonId, teacher);
        List<CourseLesson> lessons = lessonRepository.findByModule_IdOrderByPositionAsc(moduleId);
        CourseLesson target = lessons.stream()
                .filter(lesson -> lesson.getId().equals(lessonId))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Lesson not found"));
        lessons.remove(target);
        int destination = Math.min(request.getPosition(), lessons.size() + 1) - 1;
        lessons.add(destination, target);
        saveLessonOrder(lessons);
        return toModuleResponse(module, lessons, Map.of());
    }

    @Transactional(readOnly = true)
    public List<CourseModuleResponse> getCourseContent(Long courseId) {
        User user = currentUserService.getCurrentUser();
        Course course = findCourse(courseId);
        assertCanAccessContent(user, course);
        return buildContent(courseId, user);
    }

    @Transactional
    public CourseProgressResponse markLessonComplete(Long lessonId) {
        User learner = requireLearner();
        CourseLesson lesson = findLesson(lessonId);
        Course course = lesson.getModule().getCourse();
        requireActiveEnrollment(course.getId(), learner.getId());
        if (lesson.getStatus() != LessonStatus.PUBLISHED) {
            throw new ConflictException("Only published lessons can be completed");
        }
        progressRepository.findByLesson_IdAndLearner_Id(lessonId, learner.getId())
                .orElseGet(() -> progressRepository.save(
                        LessonProgress.builder()
                                .lesson(lesson)
                                .learner(learner)
                                .completedAt(LocalDateTime.now())
                                .build()
                ));
        return calculateProgress(course.getId(), learner);
    }

    @Transactional
    public CourseProgressResponse markLessonIncomplete(Long lessonId) {
        User learner = requireLearner();
        CourseLesson lesson = findLesson(lessonId);
        Course course = lesson.getModule().getCourse();
        requireActiveEnrollment(course.getId(), learner.getId());
        progressRepository.findByLesson_IdAndLearner_Id(lessonId, learner.getId())
                .ifPresent(progressRepository::delete);
        return calculateProgress(course.getId(), learner);
    }

    @Transactional(readOnly = true)
    public CourseProgressResponse getProgress(Long courseId) {
        User learner = requireLearner();
        findCourse(courseId);
        requireActiveEnrollment(courseId, learner.getId());
        return calculateProgress(courseId, learner);
    }

    private List<CourseModuleResponse> buildContent(Long courseId, User user) {
        boolean teacherView = user.getRole() == UserRole.TEACHER;
        List<CourseModule> modules = moduleRepository.findByCourse_IdOrderByPositionAsc(courseId);
        Map<Long, LessonProgress> progress = teacherView
                ? Map.of()
                : progressByLesson(courseId, user.getId());
        return modules.stream()
                .map(module -> {
                    List<CourseLesson> lessons = teacherView
                            ? lessonRepository.findByModule_IdOrderByPositionAsc(module.getId())
                            : lessonRepository.findByModule_IdAndStatusOrderByPositionAsc(
                                    module.getId(),
                                    LessonStatus.PUBLISHED
                            );
                    return toModuleResponse(module, lessons, progress);
                })
                .toList();
    }

    private Map<Long, LessonProgress> progressByLesson(Long courseId, Long learnerId) {
        List<Long> lessonIds = lessonRepository
                .findByModule_Course_IdAndStatusOrderByModule_PositionAscPositionAsc(
                        courseId,
                        LessonStatus.PUBLISHED
                )
                .stream()
                .map(CourseLesson::getId)
                .toList();
        if (lessonIds.isEmpty()) return Map.of();
        return progressRepository.findByLearner_IdAndLesson_IdIn(learnerId, lessonIds)
                .stream()
                .collect(Collectors.toMap(
                        progress -> progress.getLesson().getId(),
                        Function.identity()
                ));
    }

    private CourseProgressResponse calculateProgress(Long courseId, User learner) {
        List<CourseLesson> lessons = lessonRepository
                .findByModule_Course_IdAndStatusOrderByModule_PositionAscPositionAsc(
                        courseId,
                        LessonStatus.PUBLISHED
                );
        List<Long> lessonIds = lessons.stream().map(CourseLesson::getId).toList();
        long completed = lessonIds.isEmpty()
                ? 0
                : progressRepository
                        .findByLearner_IdAndLesson_IdIn(learner.getId(), lessonIds)
                        .size();
        long total = lessons.size();
        int percentage = total == 0 ? 0 : (int) Math.round(completed * 100.0 / total);
        return CourseProgressResponse.builder()
                .courseId(courseId)
                .totalPublishedLessons(total)
                .completedLessons(completed)
                .completionPercentage(percentage)
                .build();
    }

    private void applyLessonRequest(
            CourseLesson lesson,
            CourseLessonRequest request,
            User teacher
    ) {
        if (request.getContentType() != LessonContentType.DOCUMENT
                && request.getContentType() != LessonContentType.VIDEO) {
            throw new ConflictException(
                    "Lessons must use an uploaded AI-processable file"
            );
        }
        lesson.setTitle(request.getTitle().trim());
        lesson.setDescription(normalizeNullable(request.getDescription()));
        lesson.setContentType(request.getContentType());
        lesson.setContentText(null);
        lesson.setResourceUrl(null);
        Long previousDocumentId = lesson.getDocument() == null
                ? null : lesson.getDocument().getId();
        Document resolvedDocument = resolveDocument(request.getDocumentId(), teacher);
        lesson.setDocument(resolvedDocument);
        if (!Objects.equals(
                previousDocumentId,
                resolvedDocument == null ? null : resolvedDocument.getId()
        )) {
            lesson.setSkillExtractionStatus(SkillExtractionStatus.NOT_STARTED);
            lesson.setSkillExtractionError(null);
            lesson.setSkillExtractionAttemptedAt(null);
            lesson.setSkillExtractionCompletedAt(null);
        }
        validateLessonContent(lesson);
    }

    private Document resolveDocument(Long documentId, User teacher) {
        if (documentId == null) return null;
        Document document = documentRepository.findById(documentId)
                .orElseThrow(() -> new NotFoundException("Document not found"));
        if (document.getUser() == null
                || !document.getUser().getId().equals(teacher.getId())) {
            throw new ForbiddenException("You can only attach your own document");
        }
        if (document.getStatus() != DocumentStatus.ACTIVE || document.isTrashed()) {
            throw new ConflictException("Document is not available");
        }
        return document;
    }

    private void validateLessonContent(CourseLesson lesson) {
        switch (lesson.getContentType()) {
            case TEXT, VIDEO_LINK -> throw new ConflictException(
                    "Text and external-link lessons are no longer supported; "
                            + "attach an uploaded AI-processable file"
            );
            case DOCUMENT -> {
                if (lesson.getDocument() == null) {
                    throw new ConflictException("Document is required");
                }
                if (isVideoDocument(lesson.getDocument())) {
                    throw new ConflictException("Select a document file, not a video");
                }
                lesson.setContentText(null);
                lesson.setResourceUrl(null);
            }
            case VIDEO -> {
                if (lesson.getDocument() == null) {
                    throw new ConflictException("Uploaded video is required");
                }
                if (!isVideoDocument(lesson.getDocument())) {
                    throw new ConflictException("Selected file is not a video");
                }
                lesson.setContentText(null);
                lesson.setResourceUrl(null);
            }
        }
    }

    private boolean isVideoDocument(Document document) {
        return document.getCloudFile() != null
                && document.getCloudFile().getFileType() != null
                && document.getCloudFile().getFileType().toLowerCase().startsWith("video/");
    }

    private Course findCourse(Long courseId) {
        return courseRepository.findById(courseId)
                .orElseThrow(() -> new NotFoundException("Course not found"));
    }

    private CourseModule findModule(Long moduleId) {
        return moduleRepository.findById(moduleId)
                .orElseThrow(() -> new NotFoundException("Course module not found"));
    }

    private CourseLesson findLesson(Long lessonId) {
        return lessonRepository.findById(lessonId)
                .orElseThrow(() -> new NotFoundException("Lesson not found"));
    }

    private Course findOwnedCourse(Long courseId, User teacher) {
        Course course = findCourse(courseId);
        if (!course.getTeacher().getId().equals(teacher.getId())) {
            throw new ForbiddenException("You do not own this course");
        }
        return course;
    }

    private CourseModule findOwnedModule(Long courseId, Long moduleId, User teacher) {
        findOwnedCourse(courseId, teacher);
        CourseModule module = findModule(moduleId);
        if (!module.getCourse().getId().equals(courseId)) {
            throw new NotFoundException("Course module not found");
        }
        return module;
    }

    private CourseLesson findOwnedLesson(
            Long courseId,
            Long moduleId,
            Long lessonId,
            User teacher
    ) {
        findOwnedModule(courseId, moduleId, teacher);
        CourseLesson lesson = findLesson(lessonId);
        if (!lesson.getModule().getId().equals(moduleId)) {
            throw new NotFoundException("Lesson not found");
        }
        return lesson;
    }

    private void assertCanAccessContent(User user, Course course) {
        if (user.getRole() == UserRole.TEACHER
                && course.getTeacher().getId().equals(user.getId())) {
            return;
        }
        if (user.getRole() == UserRole.USER) {
            requireActiveEnrollment(course.getId(), user.getId());
            return;
        }
        throw new ForbiddenException("You cannot access this course content");
    }

    private void requireActiveEnrollment(Long courseId, Long learnerId) {
        if (!enrollmentRepository.existsByCourse_IdAndLearner_IdAndStatusNot(
                courseId,
                learnerId,
                EnrollmentStatus.REMOVED
        )) {
            throw new ForbiddenException("You must join this course first");
        }
    }

    private User requireTeacher() {
        User user = currentUserService.getCurrentUser();
        if (user.getRole() != UserRole.TEACHER) {
            throw new ForbiddenException("Teacher role is required");
        }
        return user;
    }

    private User requireLearner() {
        User user = currentUserService.getCurrentUser();
        if (user.getRole() != UserRole.USER) {
            throw new ForbiddenException("Student role is required");
        }
        return user;
    }

    private void normalizeModulePositions(Long courseId) {
        saveModuleOrder(moduleRepository.findByCourse_IdOrderByPositionAsc(courseId));
    }

    private void saveModuleOrder(List<CourseModule> modules) {
        for (int index = 0; index < modules.size(); index++) {
            modules.get(index).setPosition(index + 1);
        }
        moduleRepository.saveAll(modules);
    }

    private void normalizeLessonPositions(Long moduleId) {
        saveLessonOrder(lessonRepository.findByModule_IdOrderByPositionAsc(moduleId));
    }

    private void saveLessonOrder(List<CourseLesson> lessons) {
        for (int index = 0; index < lessons.size(); index++) {
            lessons.get(index).setPosition(index + 1);
        }
        lessonRepository.saveAll(lessons);
    }

    private CourseModuleResponse toModuleResponse(
            CourseModule module,
            List<CourseLesson> lessons,
            Map<Long, LessonProgress> progress
    ) {
        return CourseModuleResponse.builder()
                .id(module.getId())
                .courseId(module.getCourse().getId())
                .title(module.getTitle())
                .description(module.getDescription())
                .position(module.getPosition())
                .lessons(lessons.stream()
                        .map(lesson -> toLessonResponse(lesson, progress.get(lesson.getId())))
                        .toList())
                .createdAt(module.getCreatedAt())
                .updatedAt(module.getUpdatedAt())
                .build();
    }

    private CourseLessonResponse toLessonResponse(
            CourseLesson lesson,
            LessonProgress progress
    ) {
        Document document = lesson.getDocument();
        return CourseLessonResponse.builder()
                .id(lesson.getId())
                .moduleId(lesson.getModule().getId())
                .title(lesson.getTitle())
                .description(lesson.getDescription())
                .contentType(lesson.getContentType())
                .contentText(lesson.getContentText())
                .resourceUrl(lesson.getResourceUrl())
                .documentId(document == null ? null : document.getId())
                .documentTitle(document == null ? null : document.getTitle())
                .documentFileType(document == null || document.getCloudFile() == null
                        ? null : document.getCloudFile().getFileType())
                .documentProcessStatus(document == null
                        ? null : document.getProcessStatus())
                .status(lesson.getStatus())
                .position(lesson.getPosition())
                .skillExtractionStatus(lesson.getSkillExtractionStatus())
                .skillExtractionError(lesson.getSkillExtractionError())
                .skillExtractionAttemptedAt(lesson.getSkillExtractionAttemptedAt())
                .skillExtractionCompletedAt(lesson.getSkillExtractionCompletedAt())
                .completed(progress != null)
                .completedAt(progress == null ? null : progress.getCompletedAt())
                .createdAt(lesson.getCreatedAt())
                .updatedAt(lesson.getUpdatedAt())
                .build();
    }

    private String normalizeNullable(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void scheduleSkillExtraction(CourseLesson lesson) {
        Document document = lesson.getDocument();
        if (document == null
                || document.getProcessStatus() != DocumentProcessStatus.PROCESSED) {
            return;
        }
        if (lesson.getSkillExtractionStatus() == SkillExtractionStatus.PROCESSING
                || lesson.getSkillExtractionStatus() == SkillExtractionStatus.PENDING) {
            return;
        }
        lesson.setSkillExtractionStatus(SkillExtractionStatus.PENDING);
        lesson.setSkillExtractionError(null);
        lesson.setSkillExtractionCompletedAt(null);
        lessonRepository.save(lesson);
        Long lessonId = lesson.getId();
        runAfterCommit(() -> skillExtractionService.extractForLesson(lessonId));
    }

    private void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            action.run();
                        }
                    }
            );
        } else {
            action.run();
        }
    }
}
