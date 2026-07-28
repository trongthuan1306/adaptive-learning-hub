package com.aistudyhub.backend.service;

import com.aistudyhub.backend.dto.learningpath.LearningPathDtos.*;
import com.aistudyhub.backend.entity.*;
import com.aistudyhub.backend.enums.*;
import com.aistudyhub.backend.exception.*;
import com.aistudyhub.backend.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class LearningPathService {

    private final CurrentUserService currentUserService;
    private final CourseRepository courseRepository;
    private final CourseEnrollmentRepository enrollmentRepository;
    private final CourseModuleRepository moduleRepository;
    private final CourseLessonRepository lessonRepository;
    private final LessonProgressRepository lessonProgressRepository;
    private final CourseLearningStrategyRepository strategyRepository;
    private final StudentCourseClassificationRepository classificationRepository;
    private final StudentSkillMasteryRepository masteryRepository;
    private final CourseSkillRepository skillRepository;
    private final CourseSkillCoverageRepository coverageRepository;
    private final CourseSkillCoverageChunkRepository coverageChunkRepository;
    private final DocumentChunkRepository chunkRepository;
    private final QuizAttemptAnswerRepository answerRepository;
    private final QuizAttemptRepository attemptRepository;
    private final QuizRepository quizRepository;
    private final LearningPathRepository pathRepository;
    private final LearningPathTargetSkillRepository targetSkillRepository;
    private final LearningPathActivityRepository activityRepository;
    private final LearningPathActivitySkillRepository activitySkillRepository;
    private final LearningPathActivityChunkRepository activityChunkRepository;
    private final CourseQuizService courseQuizService;
    private final CourseEssayService courseEssayService;
    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${ai.service.base-url}")
    private String aiServiceBaseUrl;

    @Transactional
    public PathView generate(Long courseId, GenerateRequest request) {
        User teacher = requireTeacher();
        Course course = ownedCourse(courseId, teacher);
        return toView(generateInternal(course, request, null));
    }

    private LearningPath generateInternal(
            Course course,
            GenerateRequest request,
            LearningPath previousPath
    ) {
        Long courseId = course.getId();
        CourseEnrollment enrollment = enrollmentRepository
                .findByCourse_IdAndLearner_Id(courseId, request.studentId())
                .filter(item -> item.getStatus() != EnrollmentStatus.REMOVED)
                .orElseThrow(() -> new NotFoundException(
                        "Student is not enrolled in this course"
                ));
        StudentCourseClassification classification = classificationRepository
                .findByStudent_IdAndCourse_Id(request.studentId(), courseId)
                .orElseThrow(() -> new ConflictException(
                        "Student does not have enough assessment data for classification"
                ));
        if (classification.getClassification() == StudentClassification.UNASSESSED) {
            throw new ConflictException(
                    "Student must be classified before generating a learning path"
            );
        }
        CourseLearningStrategy strategy = strategyRepository
                .findByCourse_IdAndClassification(
                        courseId,
                        classification.getClassification()
                )
                .filter(item -> Boolean.TRUE.equals(item.getActive()))
                .orElseThrow(() -> new ConflictException(
                        "Configure and enable the learning strategy for this group first"
                ));
        ScopeContext scope = resolveScope(course, request.scopeType(), request.scopeId());
        if (scope.skills().isEmpty()) {
            throw new ConflictException(
                    "Selected scope has no accepted active course skills"
            );
        }

        User student = enrollment.getLearner();
        Map<Long, StudentSkillMastery> masteryBySkill = masteryRepository
                .findByStudent_IdAndCourseSkill_Course_IdAndCourseSkill_StatusOrderByMasteryScoreAsc(
                        student.getId(),
                        courseId,
                        CourseSkillStatus.ACTIVE
                )
                .stream()
                .collect(Collectors.toMap(
                        item -> item.getCourseSkill().getId(),
                        Function.identity(),
                        (first, ignored) -> first
                ));
        List<CourseSkill> promptSkills = selectPromptSkills(
                classification.getClassification(),
                strategy,
                scope,
                student,
                masteryBySkill
        );
        if (promptSkills.isEmpty()) {
            throw new ConflictException(
                    "Student has no eligible assessed skills in the selected scope"
            );
        }
        List<DocumentChunk> chunks = selectChunks(
                classification.getClassification(),
                scope,
                promptSkills
        );
        if (chunks.isEmpty()) {
            throw new ConflictException(
                    classification.getClassification() == StudentClassification.ADVANCED
                            ? "Selected scope has no AI-ready document chunks"
                            : "Selected skills do not have approved chunk evidence. "
                                    + "Rebuild skill evidence before generating a path"
            );
        }

        Map<String, Object> aiRequest = buildAiRequest(
                course,
                scope,
                student,
                classification,
                strategy,
                promptSkills,
                masteryBySkill,
                chunks
        );
        Map<?, ?> aiResponse = callAi(aiRequest);
        LearningPath path = persistGeneratedPath(
                course,
                student,
                scope,
                classification,
                strategy,
                request.dueAt(),
                Boolean.TRUE.equals(request.autoRegenerate()),
                request.regenerationIntervalDays(),
                previousPath,
                promptSkills,
                masteryBySkill,
                chunks,
                aiResponse
        );
        return path;
    }

    @Transactional
    public List<PathView> list(Long courseId, Long studentId) {
        User user = currentUserService.getCurrentUser();
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new NotFoundException("Course not found"));
        boolean teacher = course.getTeacher().getId().equals(user.getId());
        List<LearningPath> paths;
        if (teacher) {
            paths = studentId == null
                    ? pathRepository.findByCourse_IdOrderByCreatedAtDesc(courseId)
                    : pathRepository.findByCourse_IdAndStudent_IdOrderByCreatedAtDesc(
                            courseId,
                            studentId
                    );
        } else {
            requireEnrollment(courseId, user.getId());
            paths = pathRepository
                    .findByCourse_IdAndStudent_IdOrderByCreatedAtDesc(
                            courseId,
                            user.getId()
                    )
                    .stream()
                    .filter(path -> path.getStatus() != LearningPathStatus.DRAFT)
                    .toList();
        }
        paths.forEach(this::expireIfNecessary);
        return paths.stream().map(this::toView).toList();
    }

    @Transactional
    public PathView get(Long courseId, Long pathId) {
        LearningPath path = accessiblePath(courseId, pathId);
        expireIfNecessary(path);
        return toView(path);
    }

    @Transactional
    public PathView update(Long courseId, Long pathId, UpdateRequest request) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        LearningPath path = coursePath(courseId, pathId);
        if (path.getStatus() != LearningPathStatus.DRAFT) {
            throw new ConflictException("Only a draft learning path can be edited");
        }
        ScopeContext scope = resolveScope(
                path.getCourse(),
                path.getScopeType(),
                path.getModule() == null ? null : path.getModule().getId()
        );
        Map<Long, CourseSkill> allowedSkills = scope.skills().stream()
                .collect(Collectors.toMap(CourseSkill::getId, Function.identity()));
        Map<Long, DocumentChunk> allowedChunks = allScopeChunks(scope).stream()
                .collect(Collectors.toMap(
                        DocumentChunk::getId,
                        Function.identity(),
                        (first, ignored) -> first
                ));

        path.setTitle(request.title().trim());
        path.setRationale(request.rationale().trim());
        path.setTargetMastery(request.targetMastery());
        path.setDueAt(request.dueAt());
        path.setAutoRegenerate(Boolean.TRUE.equals(request.autoRegenerate()));
        path.setRegenerationIntervalDays(
                Boolean.TRUE.equals(request.autoRegenerate())
                        ? request.regenerationIntervalDays()
                        : null
        );
        pathRepository.save(path);

        activityRepository.deleteByLearningPath_Id(pathId);
        activityRepository.flush();
        for (int index = 0; index < request.activities().size(); index++) {
            ActivityInput input = request.activities().get(index);
            List<CourseSkill> skills = distinctIds(input.skillIds()).stream()
                    .map(allowedSkills::get)
                    .toList();
            List<DocumentChunk> chunks = distinctIds(input.sourceChunkIds()).stream()
                    .map(allowedChunks::get)
                    .toList();
            if (skills.stream().anyMatch(Objects::isNull)) {
                throw new ConflictException(
                        "An activity references a skill outside the selected scope"
                );
            }
            if (chunks.stream().anyMatch(Objects::isNull)) {
                throw new ConflictException(
                        "An activity references a chunk outside the selected scope"
                );
            }
            saveActivity(path, index + 1, input, skills, chunks);
        }
        return toView(path);
    }

    @Transactional
    public PathView publish(Long courseId, Long pathId) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        LearningPath path = coursePath(courseId, pathId);
        if (path.getStatus() != LearningPathStatus.DRAFT) {
            throw new ConflictException("Only a draft learning path can be published");
        }
        if (activityRepository
                .findByLearningPath_IdOrderByPositionAsc(pathId)
                .isEmpty()) {
            throw new ConflictException("Learning path has no activities");
        }
        LocalDateTime now = LocalDateTime.now();
        if (path.getDueAt() != null && !path.getDueAt().isAfter(now)) {
            throw new ConflictException("Learning path deadline must be in the future");
        }
        List<Quiz> assessments = quizRepository.findByLearningPath_Id(pathId);
        boolean hasQuiz = assessments.stream()
                .anyMatch(item -> item.getQuizType() == QuizType.MULTIPLE_CHOICE);
        boolean hasEssay = assessments.stream()
                .anyMatch(item -> item.getQuizType() == QuizType.ESSAY);
        if (Boolean.TRUE.equals(path.getFinalQuizEnabled()) && !hasQuiz) {
            throw new ConflictException("Learning path quiz has not been generated");
        }
        if (Boolean.TRUE.equals(path.getFinalEssayEnabled()) && !hasEssay) {
            throw new ConflictException("Learning path essay has not been generated");
        }
        assessments.forEach(item -> item.setStatus("PUBLISHED"));
        quizRepository.saveAll(assessments);
        path.setStatus(LearningPathStatus.PUBLISHED);
        path.setPublishedBy(teacher);
        path.setPublishedAt(now);
        return toView(pathRepository.save(path));
    }

    @Transactional
    public void deleteDraft(Long courseId, Long pathId) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        LearningPath path = coursePath(courseId, pathId);
        if (path.getStatus() != LearningPathStatus.DRAFT) {
            throw new ConflictException(
                    "Only a draft learning path can be deleted"
            );
        }
        pathRepository.delete(path);
    }

    @Transactional
    public PathView resetAssessment(
            Long courseId,
            Long pathId,
            Long assessmentId
    ) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        LearningPath path = coursePath(courseId, pathId);
        Quiz assessment = quizRepository.findById(assessmentId)
                .filter(item -> item.getLearningPath() != null
                        && item.getLearningPath().getId().equals(pathId))
                .orElseThrow(() -> new NotFoundException(
                        "Learning-path assessment not found"
                ));
        QuizAttempt attempt = attemptRepository
                .findByQuiz_IdAndStudent_IdAndValidTrueOrderByStartedAtDesc(
                        assessmentId, path.getStudent().getId())
                .stream()
                .findFirst()
                .orElseThrow(() -> new NotFoundException(
                        "No valid assessment attempt found"
                ));
        if (assessment.getQuizType() == QuizType.ESSAY) {
            courseEssayService.resetAttempt(courseId, assessmentId, attempt.getId());
        } else {
            courseQuizService.resetAttempt(courseId, assessmentId, attempt.getId());
        }
        return toView(path);
    }

    @Transactional
    public PathView completeActivity(
            Long courseId,
            Long pathId,
            Long activityId
    ) {
        User student = requireStudent();
        requireEnrollment(courseId, student.getId());
        LearningPath path = coursePath(courseId, pathId);
        if (!path.getStudent().getId().equals(student.getId())) {
            throw new ForbiddenException("Learning path does not belong to this student");
        }
        expireIfNecessary(path);
        if (path.getStatus() == LearningPathStatus.EXPIRED) {
            throw new ConflictException("Learning path deadline has passed");
        }
        if (path.getStatus() != LearningPathStatus.PUBLISHED
                && path.getStatus() != LearningPathStatus.IN_PROGRESS) {
            throw new ConflictException("Learning path is not available");
        }
        LearningPathActivity activity = activityRepository.findById(activityId)
                .filter(item -> item.getLearningPath().getId().equals(pathId))
                .orElseThrow(() -> new NotFoundException("Activity not found"));
        if (!Boolean.TRUE.equals(activity.getCompleted())) {
            activity.setCompleted(true);
            activity.setCompletedAt(LocalDateTime.now());
            activityRepository.save(activity);
        }
        List<LearningPathActivity> activities = activityRepository
                .findByLearningPath_IdOrderByPositionAsc(pathId);
        if (activities.stream().allMatch(item -> Boolean.TRUE.equals(item.getCompleted()))) {
            path.setStatus(LearningPathStatus.COMPLETED);
            path.setCompletedAt(LocalDateTime.now());
        } else {
            path.setStatus(LearningPathStatus.IN_PROGRESS);
        }
        return toView(pathRepository.save(path));
    }

    @Transactional(readOnly = true)
    public List<Long> dueForRegeneration() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime retryBefore = now.minusHours(1);
        return pathRepository
                .findTop10ByAutoRegenerateTrueAndStatusInAndDueAtLessThanEqualAndNextPathGeneratedAtIsNullOrderByDueAtAsc(
                        List.of(
                                LearningPathStatus.PUBLISHED,
                                LearningPathStatus.IN_PROGRESS,
                                LearningPathStatus.COMPLETED,
                                LearningPathStatus.EXPIRED
                        ),
                        now
                )
                .stream()
                .filter(path -> path.getRegenerationAttemptedAt() == null
                        || path.getRegenerationAttemptedAt().isBefore(retryBefore))
                .map(LearningPath::getId)
                .toList();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void regenerateOne(Long sourcePathId) {
        LearningPath source = pathRepository.findById(sourcePathId)
                .orElseThrow(() -> new NotFoundException("Learning path not found"));
        if (!Boolean.TRUE.equals(source.getAutoRegenerate())
                || source.getDueAt() == null
                || source.getDueAt().isAfter(LocalDateTime.now())
                || source.getNextPathGeneratedAt() != null) {
            return;
        }
        if (pathRepository.existsByPreviousPath_Id(sourcePathId)) {
            source.setNextPathGeneratedAt(LocalDateTime.now());
            source.setRegenerationError(null);
            pathRepository.save(source);
            return;
        }
        int intervalDays = source.getRegenerationIntervalDays() == null
                ? 2 : source.getRegenerationIntervalDays();
        source.setRegenerationAttemptedAt(LocalDateTime.now());
        if (source.getStatus() == LearningPathStatus.PUBLISHED
                || source.getStatus() == LearningPathStatus.IN_PROGRESS) {
            source.setStatus(LearningPathStatus.EXPIRED);
        }
        pathRepository.save(source);
        GenerateRequest request = new GenerateRequest(
                source.getStudent().getId(),
                source.getScopeType(),
                source.getModule() == null ? null : source.getModule().getId(),
                LocalDateTime.now().plusDays(intervalDays),
                true,
                intervalDays
        );
        generateInternal(source.getCourse(), request, source);
        source.setNextPathGeneratedAt(LocalDateTime.now());
        source.setRegenerationError(null);
        pathRepository.save(source);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordRegenerationFailure(Long sourcePathId, String message) {
        pathRepository.findById(sourcePathId).ifPresent(path -> {
            path.setRegenerationAttemptedAt(LocalDateTime.now());
            if (path.getDueAt() != null
                    && path.getDueAt().isBefore(LocalDateTime.now())
                    && (path.getStatus() == LearningPathStatus.PUBLISHED
                    || path.getStatus() == LearningPathStatus.IN_PROGRESS)) {
                path.setStatus(LearningPathStatus.EXPIRED);
            }
            path.setRegenerationError(requiredText(
                    message,
                    "Automatic learning-path generation failed",
                    10000
            ));
            pathRepository.save(path);
        });
    }

    private ScopeContext resolveScope(
            Course course,
            LearningPathScopeType scopeType,
            Long scopeId
    ) {
        if (scopeType == LearningPathScopeType.MODULE) {
            if (scopeId == null) {
                throw new ConflictException("scopeId is required for MODULE");
            }
            CourseModule module = moduleRepository.findById(scopeId)
                    .orElseThrow(() -> new NotFoundException("Module not found"));
            if (!module.getCourse().getId().equals(course.getId())) {
                throw new ForbiddenException("Module does not belong to this course");
            }
            List<CourseLesson> lessons =
                    lessonRepository.findByModule_IdOrderByPositionAsc(module.getId());
            List<CourseSkill> skills = coverageRepository
                    .findByLesson_Module_IdOrderByLesson_PositionAscCreatedAtAsc(
                            module.getId()
                    )
                    .stream()
                    .map(CourseSkillCoverage::getCourseSkill)
                    .filter(skill -> skill.getStatus() == CourseSkillStatus.ACTIVE)
                    .collect(Collectors.collectingAndThen(
                            Collectors.toMap(
                                    CourseSkill::getId,
                                    Function.identity(),
                                    (first, ignored) -> first,
                                    LinkedHashMap::new
                            ),
                            map -> List.copyOf(map.values())
                    ));
            return new ScopeContext(module, lessons, skills, module.getTitle());
        }
        if (scopeType == LearningPathScopeType.COURSE) {
            List<CourseLesson> lessons = moduleRepository
                    .findByCourse_IdOrderByPositionAsc(course.getId())
                    .stream()
                    .flatMap(module -> lessonRepository
                            .findByModule_IdOrderByPositionAsc(module.getId())
                            .stream())
                    .toList();
            List<CourseSkill> skills = skillRepository
                    .findByCourse_IdAndStatusOrderByNameAsc(
                            course.getId(),
                            CourseSkillStatus.ACTIVE
                    );
            return new ScopeContext(null, lessons, skills, course.getTitle());
        }
        throw new ConflictException("scopeType must be MODULE or COURSE");
    }

    private List<CourseSkill> selectPromptSkills(
            StudentClassification classification,
            CourseLearningStrategy strategy,
            ScopeContext scope,
            User student,
            Map<Long, StudentSkillMastery> masteryBySkill
    ) {
        int targetCount = strategy.getTargetSkillCount();
        Set<Long> scopeIds = scope.skills().stream()
                .map(CourseSkill::getId)
                .collect(Collectors.toSet());
        if (classification == StudentClassification.ADVANCED) {
            return scope.skills();
        }
        List<CourseSkill> assessed = masteryBySkill.values().stream()
                .filter(item -> scopeIds.contains(item.getCourseSkill().getId()))
                .sorted(classification == StudentClassification.NEEDS_SUPPORT
                        ? Comparator.comparing(StudentSkillMastery::getMasteryScore)
                        : Comparator.comparing(StudentSkillMastery::getMasteryScore)
                                .reversed())
                .map(StudentSkillMastery::getCourseSkill)
                .collect(Collectors.toCollection(ArrayList::new));
        if (classification == StudentClassification.NEEDS_SUPPORT) {
            return assessed.stream().limit(targetCount).toList();
        }

        LinkedHashMap<Long, CourseSkill> selected = new LinkedHashMap<>();
        assessed.stream()
                .filter(skill -> masteryBySkill.get(skill.getId()).getMasteryScore()
                        < strategy.getMasteryTarget())
                .limit(targetCount)
                .forEach(skill -> selected.put(skill.getId(), skill));
        if (selected.size() < targetCount) {
            List<Long> lessonIds = scope.lessons().stream()
                    .map(CourseLesson::getId)
                    .toList();
            Set<Long> completedLessonIds = lessonIds.isEmpty()
                    ? Set.of()
                    : lessonProgressRepository
                            .findByLearner_IdAndLesson_IdIn(student.getId(), lessonIds)
                            .stream()
                            .map(progress -> progress.getLesson().getId())
                            .collect(Collectors.toSet());
            for (CourseLesson lesson : scope.lessons()) {
                if (completedLessonIds.contains(lesson.getId())) continue;
                for (CourseSkillCoverage coverage :
                        coverageRepository.findByLesson_IdOrderByCreatedAtAsc(
                                lesson.getId()
                        )) {
                    CourseSkill skill = coverage.getCourseSkill();
                    if (skill.getStatus() == CourseSkillStatus.ACTIVE
                            && scopeIds.contains(skill.getId())) {
                        selected.putIfAbsent(skill.getId(), skill);
                    }
                    if (selected.size() >= targetCount) break;
                }
                if (selected.size() >= targetCount) break;
            }
        }
        if (selected.isEmpty()) {
            assessed.stream().limit(targetCount)
                    .forEach(skill -> selected.put(skill.getId(), skill));
        }
        return List.copyOf(selected.values());
    }

    private List<DocumentChunk> selectChunks(
            StudentClassification classification,
            ScopeContext scope,
            List<CourseSkill> promptSkills
    ) {
        if (classification == StudentClassification.ADVANCED) {
            return allScopeChunks(scope);
        }
        List<Long> skillIds = promptSkills.stream().map(CourseSkill::getId).toList();
        if (skillIds.isEmpty()) return List.of();
        return scope.module() == null
                ? coverageChunkRepository.findEvidenceChunksForCourseSkills(
                        promptSkills.get(0).getCourse().getId(),
                        skillIds
                )
                : coverageChunkRepository.findEvidenceChunksForModuleSkills(
                        scope.module().getId(),
                        skillIds
                );
    }

    private List<DocumentChunk> allScopeChunks(ScopeContext scope) {
        LinkedHashMap<Long, DocumentChunk> chunks = new LinkedHashMap<>();
        for (CourseLesson lesson : scope.lessons()) {
            if (lesson.getDocument() == null) continue;
            chunkRepository
                    .findByDocument_IdOrderByChunkIndexAsc(
                            lesson.getDocument().getId()
                    )
                    .forEach(chunk -> chunks.putIfAbsent(chunk.getId(), chunk));
        }
        return List.copyOf(chunks.values());
    }

    private Map<String, Object> buildAiRequest(
            Course course,
            ScopeContext scope,
            User student,
            StudentCourseClassification classification,
            CourseLearningStrategy strategy,
            List<CourseSkill> promptSkills,
            Map<Long, StudentSkillMastery> masteryBySkill,
            List<DocumentChunk> chunks
    ) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("courseTitle", course.getTitle());
        body.put("scopeType", scope.module() == null ? "COURSE" : "MODULE");
        body.put("scopeTitle", scope.title());
        body.put("studentId", student.getId());
        body.put("studentName", student.getFullName());
        body.put("classification", classification.getClassification().name());
        body.put("progressPercentage", scopeProgress(student, scope));

        int standardRatio = Math.max(
                0,
                100 - strategy.getReviewRatio() - strategy.getChallengeRatio()
        );
        Map<String, Object> strategyBody = new LinkedHashMap<>();
        strategyBody.put("objective", strategy.getObjective());
        strategyBody.put("teachingGuidance", strategy.getTeachingGuidance());
        strategyBody.put("targetSkillCount", strategy.getTargetSkillCount());
        strategyBody.put("activityCount", strategy.getActivityCount());
        strategyBody.put("difficulty", strategy.getDifficulty().name());
        strategyBody.put("masteryTarget", strategy.getMasteryTarget());
        strategyBody.put("reviewRatio", strategy.getReviewRatio());
        strategyBody.put("standardRatio", standardRatio);
        strategyBody.put("challengeRatio", strategy.getChallengeRatio());
        strategyBody.put("finalQuizEnabled", strategy.getFinalQuizEnabled());
        strategyBody.put(
                "finalQuizQuestionCount",
                Boolean.TRUE.equals(strategy.getFinalQuizEnabled())
                        ? strategy.getFinalQuizQuestionCount() : 0
        );
        strategyBody.put("finalEssayEnabled", strategy.getFinalEssayEnabled());
        strategyBody.put(
                "finalEssayQuestionCount",
                Boolean.TRUE.equals(strategy.getFinalEssayEnabled())
                        ? strategy.getFinalEssayQuestionCount() : 0
        );
        body.put("strategy", strategyBody);

        body.put("skills", promptSkills.stream().map(skill -> {
            StudentSkillMastery mastery = masteryBySkill.get(skill.getId());
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("id", skill.getId());
            value.put("name", skill.getName());
            value.put("description", skill.getDescription());
            value.put("assessed", mastery != null);
            value.put("mastery", mastery == null ? 0 : mastery.getMasteryScore());
            value.put(
                    "assessmentCount",
                    mastery == null ? 0 : mastery.getAssessmentCount()
            );
            value.put(
                    "incorrectCount",
                    mastery == null ? 0 : mastery.getIncorrectCount()
            );
            return value;
        }).toList());

        Set<Long> promptSkillIds = promptSkills.stream()
                .map(CourseSkill::getId)
                .collect(Collectors.toSet());
        body.put(
                "specificErrors",
                answerRepository.findRecentIncorrectAnswers(
                                student.getId(),
                                course.getId(),
                                PageRequest.of(0, 20)
                        )
                        .stream()
                        .filter(answer -> answer.getQuestion().getCourseSkill() != null)
                        .filter(answer -> promptSkillIds.contains(
                                answer.getQuestion().getCourseSkill().getId()
                        ))
                        .map(answer -> {
                            CourseSkill skill = answer.getQuestion().getCourseSkill();
                            Map<String, Object> value = new LinkedHashMap<>();
                            value.put("skillId", skill.getId());
                            value.put("skillName", skill.getName());
                            value.put(
                                    "detail",
                                    "Answered incorrectly: "
                                            + answer.getQuestion().getQuestionText()
                            );
                            return value;
                        })
                        .toList()
        );
        body.put(
                "previousPaths",
                pathRepository
                        .findByCourse_IdAndStudent_IdOrderByCreatedAtDesc(
                                course.getId(),
                                student.getId()
                        )
                        .stream()
                        .limit(5)
                        .map(path -> {
                            List<LearningPathActivity> activities = activityRepository
                                    .findByLearningPath_IdOrderByPositionAsc(path.getId());
                            Map<String, Object> value = new LinkedHashMap<>();
                            value.put("title", path.getTitle());
                            value.put("status", path.getStatus().name());
                            value.put(
                                    "completedActivities",
                                    activities.stream()
                                            .filter(item -> Boolean.TRUE.equals(
                                                    item.getCompleted()
                                            ))
                                            .count()
                            );
                            value.put("totalActivities", activities.size());
                            return value;
                        })
                        .toList()
        );
        body.put("chunks", chunks.stream().map(chunk -> {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("chunkId", chunk.getId());
            value.put("chunkIndex", chunk.getChunkIndex());
            value.put("documentId", chunk.getDocument().getId());
            value.put("documentTitle", chunk.getDocument().getTitle());
            value.put("chunkText", chunk.getChunkText());
            return value;
        }).toList());
        return body;
    }

    @SuppressWarnings("unchecked")
    private Map<?, ?> callAi(Map<String, Object> request) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            ResponseEntity<Map> response = restTemplate.postForEntity(
                    aiServiceBaseUrl + "/generate-learning-path",
                    new HttpEntity<>(request, headers),
                    Map.class
            );
            if (response.getBody() == null) {
                throw new ConflictException("AI returned an empty learning path");
            }
            return response.getBody();
        } catch (ConflictException error) {
            throw error;
        } catch (Exception error) {
            throw new ConflictException(
                    "AI learning-path generation failed: " + error.getMessage()
            );
        }
    }

    private LearningPath persistGeneratedPath(
            Course course,
            User student,
            ScopeContext scope,
            StudentCourseClassification classification,
            CourseLearningStrategy strategy,
            LocalDateTime dueAt,
            boolean autoRegenerate,
            Integer regenerationIntervalDays,
            LearningPath previousPath,
            List<CourseSkill> promptSkills,
            Map<Long, StudentSkillMastery> masteryBySkill,
            List<DocumentChunk> chunks,
            Map<?, ?> ai
    ) {
        Map<Long, CourseSkill> allowedSkills = promptSkills.stream()
                .collect(Collectors.toMap(CourseSkill::getId, Function.identity()));
        Map<Long, DocumentChunk> allowedChunks = chunks.stream()
                .collect(Collectors.toMap(
                        DocumentChunk::getId,
                        Function.identity(),
                        (first, ignored) -> first
                ));
        LearningPath path = pathRepository.save(LearningPath.builder()
                .course(course)
                .student(student)
                .strategy(strategy)
                .module(scope.module())
                .classification(classification.getClassification())
                .scopeType(scope.module() == null
                        ? LearningPathScopeType.COURSE
                        : LearningPathScopeType.MODULE)
                .scopeTitle(scope.title())
                .status(LearningPathStatus.DRAFT)
                .title(requiredText(ai.get("title"), "AI Learning Path", 255))
                .rationale(requiredText(
                        ai.get("rationale"),
                        "Personalized from the student's current evidence.",
                        20000
                ))
                .targetMastery(strategy.getMasteryTarget())
                .reviewRatio(strategy.getReviewRatio())
                .standardRatio(Math.max(
                        0,
                        100 - strategy.getReviewRatio() - strategy.getChallengeRatio()
                ))
                .challengeRatio(strategy.getChallengeRatio())
                .difficulty(strategy.getDifficulty())
                .finalQuizEnabled(Boolean.TRUE.equals(strategy.getFinalQuizEnabled()))
                .finalQuizQuestionCount(Boolean.TRUE.equals(strategy.getFinalQuizEnabled())
                        ? strategy.getFinalQuizQuestionCount() : 0)
                .finalEssayEnabled(Boolean.TRUE.equals(strategy.getFinalEssayEnabled()))
                .finalEssayQuestionCount(Boolean.TRUE.equals(strategy.getFinalEssayEnabled())
                        ? strategy.getFinalEssayQuestionCount() : 0)
                .dueAt(dueAt)
                .autoRegenerate(autoRegenerate)
                .regenerationIntervalDays(
                        autoRegenerate ? regenerationIntervalDays : null
                )
                .previousPath(previousPath)
                .generatedAt(LocalDateTime.now())
                .build());

        for (Map<?, ?> target : mapList(ai.get("targetSkills"))) {
            Long skillId = longValue(target.get("skillId"));
            CourseSkill skill = allowedSkills.get(skillId);
            if (skill == null) {
                throw new ConflictException(
                        "AI returned a target skill outside the selected scope"
                );
            }
            StudentSkillMastery mastery = masteryBySkill.get(skillId);
            targetSkillRepository.save(LearningPathTargetSkill.builder()
                    .learningPath(path)
                    .courseSkill(skill)
                    .currentMastery(mastery == null ? 0 : mastery.getMasteryScore())
                    .targetMastery((double) strategy.getMasteryTarget())
                    .reason(requiredText(
                            target.get("reason"),
                            "Selected by the personalized strategy.",
                            10000
                    ))
                    .build());
        }
        List<Map<?, ?>> activities = mapList(ai.get("activities"));
        if (activities.isEmpty()) {
            throw new ConflictException("AI returned no valid learning activities");
        }
        int position = 1;
        for (Map<?, ?> value : activities.stream()
                .limit(strategy.getActivityCount())
                .toList()) {
            List<CourseSkill> activitySkills = idList(value.get("skillIds"))
                    .stream()
                    .map(allowedSkills::get)
                    .toList();
            List<DocumentChunk> activityChunks =
                    idList(value.get("sourceChunkIds"))
                            .stream()
                            .map(allowedChunks::get)
                            .toList();
            if (activitySkills.isEmpty()
                    || activitySkills.stream().anyMatch(Objects::isNull)
                    || activityChunks.isEmpty()
                    || activityChunks.stream().anyMatch(Objects::isNull)) {
                throw new ConflictException(
                        "AI returned an activity with invalid skill or chunk evidence"
                );
            }
            LearningPathActivityType type;
            try {
                type = LearningPathActivityType.valueOf(
                        Objects.toString(value.get("type"), "STANDARD")
                                .toUpperCase(Locale.ROOT)
                );
            } catch (IllegalArgumentException error) {
                type = LearningPathActivityType.STANDARD;
            }
            saveActivity(
                    path,
                    position++,
                    new ActivityInput(
                            type,
                            requiredText(value.get("title"), "Learning activity", 255),
                            requiredText(value.get("objective"), "Practice the selected skills.", 10000),
                            requiredText(value.get("instructions"), "Complete the assigned learning task.", 30000),
                            requiredText(value.get("completionCriteria"), "Complete the activity.", 10000),
                            activitySkills.stream().map(CourseSkill::getId).toList(),
                            activityChunks.stream().map(DocumentChunk::getId).toList()
                    ),
                    activitySkills,
                    activityChunks
            );
        }
        if (targetSkillRepository
                .findByLearningPath_IdOrderByIdAsc(path.getId())
                .isEmpty()) {
            throw new ConflictException("AI returned no valid target skills");
        }
        return path;
    }

    private void saveActivity(
            LearningPath path,
            int position,
            ActivityInput input,
            List<CourseSkill> skills,
            List<DocumentChunk> chunks
    ) {
        LearningPathActivity activity = activityRepository.save(
                LearningPathActivity.builder()
                        .learningPath(path)
                        .position(position)
                        .type(input.type())
                        .title(input.title().trim())
                        .objective(input.objective().trim())
                        .instructions(input.instructions().trim())
                        .completionCriteria(input.completionCriteria().trim())
                        .completed(false)
                        .build()
        );
        activitySkillRepository.saveAll(skills.stream()
                .map(skill -> LearningPathActivitySkill.builder()
                        .activity(activity)
                        .courseSkill(skill)
                        .build())
                .toList());
        activityChunkRepository.saveAll(chunks.stream()
                .map(chunk -> LearningPathActivityChunk.builder()
                        .activity(activity)
                        .chunk(chunk)
                        .build())
                .toList());
    }

    private double scopeProgress(User student, ScopeContext scope) {
        List<Long> lessonIds = scope.lessons().stream()
                .map(CourseLesson::getId)
                .toList();
        if (lessonIds.isEmpty()) return 0;
        int completed = lessonProgressRepository
                .findByLearner_IdAndLesson_IdIn(student.getId(), lessonIds)
                .size();
        return completed * 100.0 / lessonIds.size();
    }

    private void expireIfNecessary(LearningPath path) {
        if (path.getDueAt() != null
                && path.getDueAt().isBefore(LocalDateTime.now())
                && (path.getStatus() == LearningPathStatus.PUBLISHED
                || path.getStatus() == LearningPathStatus.IN_PROGRESS)) {
            path.setStatus(LearningPathStatus.EXPIRED);
            pathRepository.save(path);
        }
    }

    private PathView toView(LearningPath path) {
        List<LearningPathActivity> activities = activityRepository
                .findByLearningPath_IdOrderByPositionAsc(path.getId());
        List<TargetSkillView> targets = targetSkillRepository
                .findByLearningPath_IdOrderByIdAsc(path.getId())
                .stream()
                .map(target -> new TargetSkillView(
                        target.getCourseSkill().getId(),
                        target.getCourseSkill().getName(),
                        target.getCurrentMastery(),
                        target.getTargetMastery(),
                        target.getReason()
                ))
                .toList();
        List<ActivityView> activityViews = activities.stream()
                .map(activity -> {
                    List<LearningPathActivitySkill> skillLinks =
                            activitySkillRepository
                                    .findByActivity_IdOrderByCourseSkill_NameAsc(
                                            activity.getId()
                                    );
                    List<SourceChunkView> sources = activityChunkRepository
                            .findByActivity_IdOrderByChunk_ChunkIndexAsc(
                                    activity.getId()
                            )
                            .stream()
                            .map(link -> {
                                DocumentChunk chunk = link.getChunk();
                                return new SourceChunkView(
                                        chunk.getId(),
                                        chunk.getDocument().getId(),
                                        chunk.getDocument().getTitle(),
                                        chunk.getChunkIndex()
                                );
                            })
                            .toList();
                    return new ActivityView(
                            activity.getId(),
                            activity.getPosition(),
                            activity.getType(),
                            activity.getTitle(),
                            activity.getObjective(),
                            activity.getInstructions(),
                            activity.getCompletionCriteria(),
                            activity.getCompleted(),
                            activity.getCompletedAt(),
                            skillLinks.stream()
                                    .map(link -> link.getCourseSkill().getId())
                                    .toList(),
                            skillLinks.stream()
                                    .map(link -> link.getCourseSkill().getName())
                                    .toList(),
                            sources
                    );
                })
                .toList();
        int completed = (int) activities.stream()
                .filter(item -> Boolean.TRUE.equals(item.getCompleted()))
                .count();
        List<AssessmentView> assessments = quizRepository
                .findByLearningPath_Id(path.getId())
                .stream()
                .map(assessment -> {
                    QuizAttempt attempt = attemptRepository
                            .findByQuiz_IdAndStudent_IdAndValidTrueOrderByStartedAtDesc(
                                    assessment.getId(),
                                    path.getStudent().getId()
                            )
                            .stream()
                            .findFirst()
                            .orElse(null);
                    return new AssessmentView(
                            assessment.getId(),
                            assessment.getQuizType(),
                            assessment.getTitle(),
                            assessment.getStatus(),
                            assessment.getQuestionCount(),
                            attempt == null ? null : attempt.getId(),
                            attempt == null ? "NOT_STARTED" : attempt.getStatus(),
                            attempt == null ? null : attempt.getPercentage(),
                            attempt == null ? null : attempt.getPassed(),
                            attempt == null && "DRAFT".equals(assessment.getStatus()),
                            attempt != null
                    );
                })
                .toList();
        return new PathView(
                path.getId(),
                path.getCourse().getId(),
                path.getStudent().getId(),
                path.getStudent().getFullName(),
                path.getClassification(),
                path.getScopeType(),
                path.getModule() == null ? null : path.getModule().getId(),
                path.getScopeTitle(),
                path.getStatus(),
                path.getTitle(),
                path.getRationale(),
                path.getTargetMastery(),
                path.getReviewRatio(),
                path.getStandardRatio(),
                path.getChallengeRatio(),
                path.getDifficulty(),
                path.getFinalQuizEnabled(),
                path.getFinalQuizQuestionCount(),
                path.getFinalEssayEnabled(),
                path.getFinalEssayQuestionCount(),
                completed,
                activities.size(),
                path.getDueAt(),
                path.getAutoRegenerate(),
                path.getRegenerationIntervalDays(),
                path.getPreviousPath() == null
                        ? null : path.getPreviousPath().getId(),
                path.getNextPathGeneratedAt(),
                path.getRegenerationError(),
                path.getPublishedAt(),
                path.getCompletedAt(),
                path.getGeneratedAt(),
                path.getCreatedAt(),
                path.getUpdatedAt(),
                targets,
                activityViews,
                assessments
        );
    }

    private LearningPath accessiblePath(Long courseId, Long pathId) {
        User user = currentUserService.getCurrentUser();
        LearningPath path = coursePath(courseId, pathId);
        if (path.getCourse().getTeacher().getId().equals(user.getId())) return path;
        requireEnrollment(courseId, user.getId());
        if (!path.getStudent().getId().equals(user.getId())
                || path.getStatus() == LearningPathStatus.DRAFT) {
            throw new ForbiddenException("Learning path is not available");
        }
        return path;
    }

    private LearningPath coursePath(Long courseId, Long pathId) {
        return pathRepository.findById(pathId)
                .filter(path -> path.getCourse().getId().equals(courseId))
                .orElseThrow(() -> new NotFoundException("Learning path not found"));
    }

    private Course ownedCourse(Long courseId, User teacher) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new NotFoundException("Course not found"));
        if (!course.getTeacher().getId().equals(teacher.getId())) {
            throw new ForbiddenException("You do not own this course");
        }
        return course;
    }

    private void requireEnrollment(Long courseId, Long studentId) {
        if (!enrollmentRepository.existsByCourse_IdAndLearner_IdAndStatusNot(
                courseId,
                studentId,
                EnrollmentStatus.REMOVED
        )) {
            throw new ForbiddenException("You are not enrolled in this course");
        }
    }

    private User requireTeacher() {
        User user = currentUserService.getCurrentUser();
        if (user.getRole() != UserRole.TEACHER) {
            throw new ForbiddenException("Teacher role is required");
        }
        return user;
    }

    private User requireStudent() {
        User user = currentUserService.getCurrentUser();
        if (user.getRole() != UserRole.USER) {
            throw new ForbiddenException("Student role is required");
        }
        return user;
    }

    private List<Long> distinctIds(List<Long> ids) {
        return ids == null ? List.of() : List.copyOf(new LinkedHashSet<>(ids));
    }

    private List<Map<?, ?>> mapList(Object raw) {
        if (!(raw instanceof List<?> values)) return List.of();
        List<Map<?, ?>> result = new ArrayList<>();
        for (Object value : values) {
            if (value instanceof Map<?, ?> map) result.add(map);
        }
        return List.copyOf(result);
    }

    private List<Long> idList(Object raw) {
        if (!(raw instanceof Collection<?> values)) return List.of();
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        values.stream()
                .filter(Number.class::isInstance)
                .map(Number.class::cast)
                .map(Number::longValue)
                .forEach(ids::add);
        return List.copyOf(ids);
    }

    private Long longValue(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }

    private String requiredText(Object value, String fallback, int maxLength) {
        String text = Objects.toString(value, "").trim();
        if (text.isEmpty()) text = fallback;
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }

    private record ScopeContext(
            CourseModule module,
            List<CourseLesson> lessons,
            List<CourseSkill> skills,
            String title
    ) {}
}
