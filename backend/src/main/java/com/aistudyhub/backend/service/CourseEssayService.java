package com.aistudyhub.backend.service;

import com.aistudyhub.backend.dto.courseessay.CourseEssayDtos.*;
import com.aistudyhub.backend.dto.python.EssayAiDtos.*;
import com.aistudyhub.backend.entity.*;
import com.aistudyhub.backend.enums.*;
import com.aistudyhub.backend.exception.*;
import com.aistudyhub.backend.repository.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.time.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CourseEssayService {

    private final CurrentUserService currentUserService;
    private final CourseRepository courseRepository;
    private final CourseEnrollmentRepository enrollmentRepository;
    private final CourseSkillRepository skillRepository;
    private final CourseModuleRepository moduleRepository;
    private final CourseLessonRepository lessonRepository;
    private final DocumentChunkRepository chunkRepository;
    private final QuizRepository quizRepository;
    private final LearningPathRepository learningPathRepository;
    private final QuizQuestionRepository questionRepository;
    private final QuizAttemptRepository attemptRepository;
    private final QuizAttemptAnswerRepository answerRepository;
    private final EssayRubricRepository rubricRepository;
    private final EssayRubricCriterionRepository criterionRepository;
    private final EssayGradingResultRepository gradingRepository;
    private final EssayCriterionGradeRepository criterionGradeRepository;
    private final EssayGradeRevisionRepository revisionRepository;
    private final StudentSkillMasteryRepository masteryRepository;
    private final StudentClassificationService classificationService;
    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${ai.service.base-url}")
    private String aiServiceBaseUrl;

    @Transactional
    public EssayView create(Long courseId, CreateRequest request) {
        User teacher = requireTeacher();
        Course course = ownedCourse(courseId, teacher);
        User assignedStudent = assignedStudent(courseId, request.assignedStudentId());
        LearningPath learningPath = learningPath(
                courseId, request.learningPathId(), assignedStudent);
        Quiz quiz = quizRepository.save(Quiz.builder()
                .course(course)
                .user(teacher)
                .assignedStudent(assignedStudent)
                .learningPath(learningPath)
                .title(request.title().trim())
                .difficulty(QuizDifficulty.MEDIUM)
                .quizType(QuizType.ESSAY)
                .questionCount(request.questions().size())
                .status("DRAFT")
                .durationMinutes(request.durationMinutes())
                .passingScore(request.passingScore())
                .reviewEnabled(request.reviewEnabled())
                .build());

        List<QuizQuestion> questions = new ArrayList<>();
        for (int questionIndex = 0; questionIndex < request.questions().size(); questionIndex++) {
            QuestionInput input = request.questions().get(questionIndex);
            List<CourseSkill> skills = new ArrayList<>();
            int totalPoints = 0;
            for (CriterionInput criterion : input.criteria()) {
                CourseSkill skill = skillRepository.findById(criterion.skillId())
                        .orElseThrow(() -> new NotFoundException("Skill not found"));
                if (!skill.getCourse().getId().equals(courseId)
                        || skill.getStatus() != CourseSkillStatus.ACTIVE) {
                    throw new ForbiddenException("Rubric skill is not active in this course");
                }
                skills.add(skill);
                totalPoints += criterion.maxPoints();
            }
            if (totalPoints > 100) {
                throw new ConflictException("Each essay question must not exceed 100 points");
            }
            QuizQuestion question = questionRepository.save(QuizQuestion.builder()
                    .quiz(quiz)
                    .questionText(input.text().trim())
                    .referenceAnswer(input.referenceAnswer().trim())
                    .questionOrder(questionIndex + 1)
                    .courseSkill(skills.get(0))
                    .points(totalPoints)
                    .build());
            EssayRubric rubric = rubricRepository.save(EssayRubric.builder()
                    .question(question)
                    .version(1)
                    .totalPoints(totalPoints)
                    .active(true)
                    .build());
            for (int criterionIndex = 0; criterionIndex < input.criteria().size(); criterionIndex++) {
                CriterionInput criterion = input.criteria().get(criterionIndex);
                criterionRepository.save(EssayRubricCriterion.builder()
                        .rubric(rubric)
                        .courseSkill(skills.get(criterionIndex))
                        .name(criterion.name().trim())
                        .description(criterion.description().trim())
                        .maxPoints(criterion.maxPoints())
                        .position(criterionIndex + 1)
                        .build());
            }
            questions.add(question);
        }
        quiz.setQuestions(questions);
        return essayView(quiz, true);
    }

    @Transactional(readOnly = true)
    public AiDraftResponse generateDraft(Long courseId, AiDraftRequest request) {
        User teacher = requireTeacher();
        Course course = ownedCourse(courseId, teacher);
        String mode = request.mode().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("PRESERVE_AND_FILL", "IMPROVE_AND_COMPLETE").contains(mode)) {
            throw new ConflictException(
                    "mode must be PRESERVE_AND_FILL or IMPROVE_AND_COMPLETE");
        }
        String difficulty = request.difficulty().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("EASY", "MEDIUM", "HARD").contains(difficulty)) {
            throw new ConflictException("difficulty must be EASY, MEDIUM or HARD");
        }
        List<AiQuestionDraft> teacherQuestions = Optional
                .ofNullable(request.questions()).orElse(List.of());
        if (teacherQuestions.size() > 20) {
            throw new ConflictException("An essay draft cannot exceed 20 questions");
        }
        int questionCount = Math.max(request.questionCount(), teacherQuestions.size());

        List<CourseSkill> skills = skillRepository
                .findByCourse_IdAndStatusOrderByNameAsc(
                        courseId, CourseSkillStatus.ACTIVE);
        if (skills.isEmpty()) {
            throw new ConflictException(
                    "Create and approve at least one Course Skill before using AI");
        }
        Map<Long, CourseSkill> skillsById = skills.stream().collect(
                Collectors.toMap(CourseSkill::getId, Function.identity()));
        validateTeacherDraftSkills(teacherQuestions, skillsById);

        List<CourseLesson> lessons = resolveScopeLessons(
                courseId, request.scopeType(), request.scopeId());
        List<GenerationChunk> chunks = lessonChunks(lessons);
        if (chunks.isEmpty()) {
            throw new ConflictException(
                    "Selected scope has no AI-ready text lesson or processed document");
        }

        List<GenerationQuestionDraft> pythonDrafts = teacherQuestions.stream()
                .map(question -> new GenerationQuestionDraft(
                        clean(question.text()),
                        clean(question.referenceAnswer()),
                        Optional.ofNullable(question.criteria()).orElse(List.of())
                                .stream()
                                .map(criterion -> new GenerationCriterionDraft(
                                        clean(criterion.name()),
                                        clean(criterion.description()),
                                        criterion.skillId(),
                                        criterion.maxPoints()))
                                .toList()))
                .toList();
        GenerationRequest aiRequest = new GenerationRequest(
                course.getTitle(),
                scopeLabel(request.scopeType(), lessons),
                mode,
                difficulty,
                questionCount,
                clean(request.title()),
                skills.stream().map(skill -> new GenerationSkill(
                        skill.getId(), skill.getName(), skill.getDescription()))
                        .toList(),
                pythonDrafts,
                chunks
        );
        GenerationResponse aiResponse;
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            aiResponse = restTemplate.postForEntity(
                    aiServiceBaseUrl + "/generate-essay-draft",
                    new HttpEntity<>(aiRequest, headers),
                    GenerationResponse.class
            ).getBody();
        } catch (Exception error) {
            throw new ConflictException(
                    "AI essay draft generation failed: " + error.getMessage());
        }
        if (aiResponse == null || aiResponse.questions() == null
                || aiResponse.questions().size() != questionCount) {
            throw new ConflictException(
                    "AI returned an incomplete essay draft");
        }

        List<QuestionInput> generated = new ArrayList<>();
        for (int index = 0; index < aiResponse.questions().size(); index++) {
            GeneratedQuestion aiQuestion = aiResponse.questions().get(index);
            AiQuestionDraft teacherQuestion = index < teacherQuestions.size()
                    ? teacherQuestions.get(index) : null;
            generated.add(toQuestionInput(
                    aiQuestion,
                    "PRESERVE_AND_FILL".equals(mode) ? teacherQuestion : null,
                    skillsById
            ));
        }
        String generatedTitle = nonBlank(
                aiResponse.title(), "Bài kiểm tra tự luận - " + course.getTitle());
        if ("PRESERVE_AND_FILL".equals(mode) && clean(request.title()) != null) {
            generatedTitle = request.title().trim();
        }
        return new AiDraftResponse(generatedTitle, generated);
    }

    @Transactional(readOnly = true)
    public List<EssayView> list(Long courseId) {
        User user = currentUserService.getCurrentUser();
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new NotFoundException("Course not found"));
        boolean teacher = user.getRole() == UserRole.TEACHER
                && course.getTeacher().getId().equals(user.getId());
        if (!teacher) requireEnrollment(courseId, user.getId());
        return quizRepository.findByCourse_IdAndQuizTypeOrderByCreatedAtDesc(
                        courseId,
                        QuizType.ESSAY
                ).stream()
                .filter(quiz -> teacher || "PUBLISHED".equals(quiz.getStatus()))
                .filter(quiz -> teacher
                        || quiz.getAssignedStudent() == null
                        || quiz.getAssignedStudent().getId().equals(user.getId()))
                .map(quiz -> essayView(quiz, teacher))
                .toList();
    }

    @Transactional
    public EssayView publish(Long courseId, Long essayId) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        Quiz essay = essay(courseId, essayId);
        essay.setStatus("PUBLISHED");
        return essayView(quizRepository.save(essay), true);
    }

    @Transactional
    public EssayView updateDraft(
            Long courseId,
            Long essayId,
            UpdateRequest request
    ) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        Quiz essay = essay(courseId, essayId);
        if (!"DRAFT".equals(essay.getStatus())) {
            throw new ConflictException("Only a draft essay can be edited");
        }
        if (essay.getAssignedStudent() != null
                && attemptRepository.existsByQuiz_IdAndStudent_IdAndValidTrue(
                        essayId, essay.getAssignedStudent().getId())) {
            throw new ConflictException("An essay with a submission cannot be edited");
        }
        if (essay.getQuestions().size() != request.questions().size()) {
            throw new ConflictException(
                    "Question count cannot be changed after generation"
            );
        }
        essay.setTitle(request.title().trim());
        essay.setDurationMinutes(request.durationMinutes());
        essay.setPassingScore(request.passingScore());
        essay.setReviewEnabled(request.reviewEnabled());
        for (int questionIndex = 0;
             questionIndex < request.questions().size();
             questionIndex++) {
            QuestionInput input = request.questions().get(questionIndex);
            QuizQuestion question = essay.getQuestions().get(questionIndex);
            EssayRubric rubric = rubricRepository
                    .findByQuestion_IdAndActiveTrue(question.getId())
                    .orElseThrow(() -> new NotFoundException(
                            "Essay rubric not found"
                    ));
            List<EssayRubricCriterion> criteria = criterionRepository
                    .findByRubric_IdOrderByPositionAsc(rubric.getId());
            if (criteria.size() != input.criteria().size()) {
                throw new ConflictException(
                        "Rubric criterion count cannot be changed"
                );
            }
            question.setQuestionText(input.text().trim());
            question.setReferenceAnswer(input.referenceAnswer().trim());
            int totalPoints = 0;
            for (int criterionIndex = 0;
                 criterionIndex < input.criteria().size();
                 criterionIndex++) {
                CriterionInput criterionInput =
                        input.criteria().get(criterionIndex);
                CourseSkill skill = skillRepository
                        .findById(criterionInput.skillId())
                        .filter(value -> value.getCourse().getId().equals(courseId))
                        .orElseThrow(() -> new NotFoundException(
                                "Course skill not found"
                        ));
                EssayRubricCriterion criterion = criteria.get(criterionIndex);
                criterion.setName(criterionInput.name().trim());
                criterion.setDescription(criterionInput.description().trim());
                criterion.setCourseSkill(skill);
                criterion.setMaxPoints(criterionInput.maxPoints());
                totalPoints += criterionInput.maxPoints();
            }
            question.setPoints(totalPoints);
            rubric.setTotalPoints(totalPoints);
            criterionRepository.saveAll(criteria);
            rubricRepository.save(rubric);
        }
        quizRepository.save(essay);
        return essayView(essay, true);
    }

    @Transactional
    public void deleteDraft(Long courseId, Long essayId) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        Quiz essay = essay(courseId, essayId);
        if (!"DRAFT".equals(essay.getStatus())) {
            throw new ConflictException("Only a draft essay can be deleted");
        }
        if (essay.getLearningPath() != null) {
            throw new ConflictException(
                    "A learning-path essay can only be removed with its draft path"
            );
        }
        quizRepository.delete(essay);
    }

    @Transactional
    public StartResponse start(Long courseId, Long essayId) {
        User student = requireStudent();
        requireEnrollment(courseId, student.getId());
        Quiz essay = essay(courseId, essayId);
        if (essay.getAssignedStudent() != null
                && !essay.getAssignedStudent().getId().equals(student.getId())) {
            throw new ForbiddenException("This essay is assigned to another student");
        }
        if (!"PUBLISHED".equals(essay.getStatus())) {
            throw new ForbiddenException("Essay is not published");
        }
        if (attemptRepository.existsByQuiz_IdAndStudent_IdAndValidTrue(
                essayId, student.getId())) {
            throw new ConflictException(
                    "You have already used your only attempt. Ask the teacher to allow a retake");
        }
        LocalDateTime started = LocalDateTime.now();
        QuizAttempt attempt = attemptRepository.save(QuizAttempt.builder()
                .quiz(essay)
                .student(student)
                .status("IN_PROGRESS")
                .startedAt(started)
                .valid(true)
                .build());
        return new StartResponse(
                attempt.getId(),
                started,
                started.plusMinutes(essay.getDurationMinutes()),
                essayView(essay, false)
        );
    }

    @Transactional
    public SubmissionView submit(
            Long courseId,
            Long essayId,
            Long attemptId,
            SubmitRequest request
    ) {
        User student = requireStudent();
        Quiz essay = essay(courseId, essayId);
        QuizAttempt attempt = ownedAttempt(attemptId, essayId, student.getId());
        if (!"IN_PROGRESS".equals(attempt.getStatus())) {
            throw new ConflictException("Essay attempt has already been submitted");
        }
        Map<Long, String> submitted = request.answers().stream()
                .collect(Collectors.toMap(
                        AnswerInput::questionId,
                        answer -> answer.text().trim(),
                        (first, replacement) -> replacement
                ));
        if (essay.getQuestions().stream().anyMatch(q -> !submitted.containsKey(q.getId()))) {
            throw new ConflictException("Every essay question requires an answer");
        }
        LocalDateTime now = LocalDateTime.now();
        attempt.setSubmittedAt(now);
        attempt.setDurationSeconds((int) Duration.between(attempt.getStartedAt(), now).getSeconds());
        attempt.setStatus("SUBMITTED");
        attemptRepository.save(attempt);

        for (QuizQuestion question : essay.getQuestions()) {
            answerRepository.save(QuizAttemptAnswer.builder()
                    .attempt(attempt)
                    .question(question)
                    .answerText(submitted.get(question.getId()))
                    .build());
        }
        return submissionView(attempt, false);
    }

    @Transactional
    public void cancel(Long courseId, Long essayId, Long attemptId) {
        User student = requireStudent();
        essay(courseId, essayId);
        QuizAttempt attempt = ownedAttempt(attemptId, essayId, student.getId());
        if (!"IN_PROGRESS".equals(attempt.getStatus())) return;
        LocalDateTime now = LocalDateTime.now();
        attempt.setStatus("CANCELLED");
        attempt.setSubmittedAt(now);
        attempt.setDurationSeconds(
                (int) Duration.between(attempt.getStartedAt(), now).getSeconds());
        attemptRepository.save(attempt);
    }

    @Transactional
    public void resetAttempt(Long courseId, Long essayId, Long attemptId) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        Quiz essay = essay(courseId, essayId);
        QuizAttempt attempt = attemptIncludingInvalid(attemptId, essayId);
        if (!Boolean.TRUE.equals(attempt.getValid())) return;
        if ("AI_GRADING".equals(attempt.getStatus())) {
            throw new ConflictException(
                    "Wait for the active AI grading request to finish before allowing a retake");
        }
        attempt.setValid(false);
        attempt.setStatus("INVALIDATED");
        attempt.setInvalidatedAt(LocalDateTime.now());
        attempt.setInvalidatedBy(teacher);
        attemptRepository.save(attempt);
        classificationService.recalculate(
                attempt.getStudent(), essay.getCourse(), LocalDateTime.now());
    }

    @Transactional(readOnly = true)
    public List<SubmissionView> submissions(Long courseId, Long essayId) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        essay(courseId, essayId);
        return attemptRepository.findByQuiz_IdOrderBySubmittedAtDesc(essayId).stream()
                .filter(attempt -> Boolean.TRUE.equals(attempt.getValid()))
                .filter(attempt -> !"IN_PROGRESS".equals(attempt.getStatus()))
                .map(attempt -> submissionView(attempt, true))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RosterItemView> roster(Long courseId, Long essayId) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        essay(courseId, essayId);
        return enrollmentRepository.findByCourse_IdAndStatusNotOrderByEnrolledAtAsc(
                        courseId,
                        EnrollmentStatus.REMOVED
                ).stream()
                .map(enrollment -> {
                    User student = enrollment.getLearner();
                    QuizAttempt latest = attemptRepository
                            .findByQuiz_IdAndStudent_IdAndValidTrueOrderByStartedAtDesc(
                                    essayId,
                                    student.getId()
                            ).stream()
                            .findFirst()
                            .orElse(null);
                    if (latest == null) {
                        return new RosterItemView(
                                student.getId(),
                                student.getFullName(),
                                student.getEmail(),
                                null,
                                "NOT_STARTED",
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                0,
                                null,
                                null,
                                null,
                                null,
                                false
                        );
                    }
                    return new RosterItemView(
                            student.getId(),
                            student.getFullName(),
                            student.getEmail(),
                            latest.getId(),
                            latest.getStatus(),
                            latest.getStartedAt(),
                            latest.getSubmittedAt(),
                            latest.getDurationSeconds(),
                            latest.getScore(),
                            latest.getMaxScore(),
                            latest.getPercentage(),
                            latest.getPassed(),
                            Optional.ofNullable(latest.getAiRetryCount()).orElse(0),
                            latest.getAiQueuedAt(),
                            latest.getAiStartedAt(),
                            latest.getAiFinishedAt(),
                            latest.getAiError(),
                            canQueue(latest.getStatus())
                    );
                })
                .toList();
    }

    @Transactional
    public AiQueueResponse queueForAi(
            Long courseId,
            Long essayId,
            AiQueueRequest request
    ) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        essay(courseId, essayId);
        List<AiQueueItem> items = new ArrayList<>();
        int accepted = 0;
        for (Long attemptId : new LinkedHashSet<>(request.attemptIds())) {
            QuizAttempt attempt;
            try {
                attempt = attempt(attemptId, essayId);
            } catch (NotFoundException error) {
                items.add(new AiQueueItem(attemptId, "SKIPPED", error.getMessage()));
                continue;
            }
            if (!canQueue(attempt.getStatus())) {
                items.add(new AiQueueItem(
                        attemptId,
                        attempt.getStatus(),
                        "Submission is not eligible for AI grading"
                ));
                continue;
            }
            LocalDateTime now = LocalDateTime.now();
            attempt.setStatus("AI_QUEUED");
            attempt.setAiRetryCount(0);
            attempt.setAiQueuedAt(now);
            attempt.setAiStartedAt(null);
            attempt.setAiFinishedAt(null);
            attempt.setAiError(null);
            attemptRepository.save(attempt);
            accepted++;
            items.add(new AiQueueItem(attemptId, "AI_QUEUED", null));
        }
        return new AiQueueResponse(accepted, items.size() - accepted, items);
    }

    @Transactional
    public SubmissionView startManualGrading(
            Long courseId,
            Long essayId,
            Long attemptId
    ) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        essay(courseId, essayId);
        QuizAttempt attempt = attempt(attemptId, essayId);
        if (!"SUBMITTED".equals(attempt.getStatus())) {
            throw new ConflictException(
                    "Only a submitted, ungraded essay can start manual grading"
            );
        }
        List<QuizAttemptAnswer> answers = answerRepository.findByAttempt_Id(attemptId);
        if (answers.isEmpty()) {
            throw new ConflictException("Submission has no answers");
        }
        for (QuizAttemptAnswer answer : answers) {
            if (gradingRepository.findByAnswer_Id(answer.getId()).isPresent()) {
                throw new ConflictException("Submission already has grading data");
            }
            QuizQuestion question = answer.getQuestion();
            EssayRubric rubric = rubricRepository
                    .findByQuestion_IdAndActiveTrue(question.getId())
                    .orElseThrow(() -> new NotFoundException("Essay rubric not found"));
            List<EssayRubricCriterion> criteria =
                    criterionRepository.findByRubric_IdOrderByPositionAsc(rubric.getId());
            EssayGradingResult result = gradingRepository.save(
                    EssayGradingResult.builder()
                            .answer(answer)
                            .status(EssayGradingStatus.MANUAL_GRADING)
                            .aiTotalScore(0.0)
                            .finalTotalScore(0.0)
                            .aiOverallFeedback(
                                    "This submission was not sent to AI."
                            )
                            .finalOverallFeedback(
                                    "Teacher feedback has not been entered yet."
                            )
                            .aiConfidence(0.0)
                            .promptVersion("manual-v1")
                            .gradedAt(LocalDateTime.now())
                            .build()
            );
            for (EssayRubricCriterion criterion : criteria) {
                criterionGradeRepository.save(EssayCriterionGrade.builder()
                        .gradingResult(result)
                        .criterion(criterion)
                        .aiScore(0.0)
                        .finalScore(0.0)
                        .aiReason("This submission was not graded by AI.")
                        .finalReason("Teacher must provide a grading reason.")
                        .aiConfidence(0.0)
                        .edited(false)
                        .build());
            }
        }
        attempt.setStatus("NEEDS_REVIEW");
        attempt.setAiError(null);
        attemptRepository.save(attempt);
        return submissionView(attempt, true);
    }

    @Transactional
    public SubmissionView updateGrading(
            Long courseId,
            Long essayId,
            Long attemptId,
            UpdateGradingRequest request
    ) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        essay(courseId, essayId);
        QuizAttempt attempt = attempt(attemptId, essayId);
        if ("RELEASED".equals(attempt.getStatus())) {
            throw new ConflictException("Released grading cannot be edited");
        }
        if ("AI_QUEUED".equals(attempt.getStatus())
                || "AI_GRADING".equals(attempt.getStatus())) {
            throw new ConflictException("AI grading is still in progress");
        }
        Map<Long, EssayGradingResult> results = answerRepository.findByAttempt_Id(attemptId)
                .stream()
                .map(answer -> gradingRepository.findByAnswer_Id(answer.getId())
                        .orElseThrow(() -> new NotFoundException("Essay grading not found")))
                .collect(Collectors.toMap(EssayGradingResult::getId, Function.identity()));

        for (AnswerGradeEdit edit : request.answers()) {
            EssayGradingResult result = Optional.ofNullable(results.get(edit.gradingResultId()))
                    .orElseThrow(() -> new ForbiddenException(
                            "Grading result does not belong to this submission"
                    ));
            List<EssayCriterionGrade> grades =
                    criterionGradeRepository.findByGradingResult_IdOrderByCriterion_PositionAsc(
                            result.getId()
                    );
            String before = snapshot(result, grades);
            Map<Long, EssayCriterionGrade> byId = grades.stream()
                    .collect(Collectors.toMap(EssayCriterionGrade::getId, Function.identity()));
            for (CriterionEdit criterionEdit : edit.criteria()) {
                EssayCriterionGrade grade = Optional.ofNullable(
                                byId.get(criterionEdit.criterionGradeId()))
                        .orElseThrow(() -> new ForbiddenException(
                                "Criterion grade does not belong to this grading result"
                        ));
                if (criterionEdit.finalScore() > grade.getCriterion().getMaxPoints()) {
                    throw new ConflictException(
                            "Criterion score cannot exceed its maximum points"
                    );
                }
                grade.setFinalScore(criterionEdit.finalScore());
                grade.setFinalReason(criterionEdit.finalReason().trim());
                grade.setFinalEvidence(clean(criterionEdit.finalEvidence()));
                grade.setFinalImprovement(clean(criterionEdit.finalImprovement()));
                grade.setTeacherNote(clean(criterionEdit.teacherNote()));
                grade.setEdited(isEdited(grade));
                criterionGradeRepository.save(grade);
            }
            result.setFinalOverallFeedback(edit.finalOverallFeedback().trim());
            result.setFinalTotalScore(grades.stream()
                    .mapToDouble(EssayCriterionGrade::getFinalScore)
                    .sum());
            result.setReviewedBy(teacher);
            result.setReviewedAt(LocalDateTime.now());
            boolean feedbackEdited = !Objects.equals(
                    result.getFinalOverallFeedback(),
                    result.getAiOverallFeedback()
            );
            result.setStatus(feedbackEdited || grades.stream()
                    .map(EssayCriterionGrade::getEdited)
                    .anyMatch(Boolean.TRUE::equals)
                    ? EssayGradingStatus.TEACHER_EDITED
                    : EssayGradingStatus.AI_GRADED);
            gradingRepository.save(result);
            String after = snapshot(result, grades);
            revisionRepository.save(EssayGradeRevision.builder()
                    .gradingResult(result)
                    .teacher(teacher)
                    .snapshotBefore(before)
                    .snapshotAfter(after)
                    .note(clean(edit.revisionNote()))
                    .build());
        }
        if ("GRADED".equals(attempt.getStatus())) {
            attempt.setStatus("NEEDS_REVIEW");
            attempt.setScore(null);
            attempt.setMaxScore(null);
            attempt.setPercentage(null);
            attempt.setPassed(null);
            attemptRepository.save(attempt);
        } else if ("AI_FAILED".equals(attempt.getStatus())) {
            attempt.setStatus("NEEDS_REVIEW");
            attemptRepository.save(attempt);
        }
        return submissionView(attempt, true);
    }

    @Transactional
    public SubmissionView reopenGrading(Long courseId, Long essayId, Long attemptId) {
        User teacher = requireTeacher();
        Course course = ownedCourse(courseId, teacher);
        essay(courseId, essayId);
        QuizAttempt attempt = attempt(attemptId, essayId);
        if (!"RELEASED".equals(attempt.getStatus())) {
            throw new ConflictException("Only a released grading can be reopened");
        }
        List<EssayGradingResult> results = gradingResults(attemptId);
        if (results.isEmpty()) {
            throw new ConflictException("Submission has no grading results");
        }
        LocalDateTime now = LocalDateTime.now();
        for (EssayGradingResult result : results) {
            List<EssayCriterionGrade> grades =
                    criterionGradeRepository.findByGradingResult_IdOrderByCriterion_PositionAsc(
                            result.getId()
                    );
            String before = snapshot(result, grades);
            LocalDateTime previousRelease = result.getReleasedAt();
            result.setStatus(EssayGradingStatus.TEACHER_EDITED);
            result.setReviewedBy(teacher);
            result.setReviewedAt(now);
            gradingRepository.save(result);
            revisionRepository.save(EssayGradeRevision.builder()
                    .gradingResult(result)
                    .teacher(teacher)
                    .snapshotBefore(before)
                    .snapshotAfter(snapshot(result, grades))
                    .note(previousRelease == null
                            ? "Teacher reopened the released grading for correction."
                            : "Teacher reopened the grading released at "
                                    + previousRelease + " for correction.")
                    .build());
        }
        attempt.setStatus("NEEDS_REVIEW");
        attempt.setScore(null);
        attempt.setMaxScore(null);
        attempt.setPercentage(null);
        attempt.setPassed(null);
        attemptRepository.save(attempt);
        rebuildMastery(attempt.getStudent(), course, now);
        classificationService.recalculate(attempt.getStudent(), course, now);
        return submissionView(attempt, true);
    }

    @Transactional
    public SubmissionView approve(Long courseId, Long essayId, Long attemptId) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        Quiz essay = essay(courseId, essayId);
        QuizAttempt attempt = attempt(attemptId, essayId);
        if ("RELEASED".equals(attempt.getStatus())) {
            throw new ConflictException("Released grading cannot be approved again");
        }
        List<EssayGradingResult> results = gradingResults(attemptId);
        if (results.isEmpty()) throw new ConflictException("Submission has no grading results");
        double score = results.stream()
                .mapToDouble(result -> Optional.ofNullable(result.getFinalTotalScore()).orElse(0.0))
                .sum();
        int max = essay.getQuestions().stream().mapToInt(QuizQuestion::getPoints).sum();
        double percentage = max == 0 ? 0 : score * 100.0 / max;
        LocalDateTime now = LocalDateTime.now();
        results.forEach(result -> {
            result.setStatus(EssayGradingStatus.APPROVED);
            result.setReviewedBy(teacher);
            result.setReviewedAt(now);
            gradingRepository.save(result);
            QuizAttemptAnswer answer = result.getAnswer();
            int awardedPoints = (int) Math.round(
                    Optional.ofNullable(result.getFinalTotalScore()).orElse(0.0)
            );
            answer.setAwardedPoints(awardedPoints);
            answer.setCorrect(
                    awardedPoints >= Math.ceil(answer.getQuestion().getPoints() * 0.6)
            );
            answerRepository.save(answer);
        });
        attempt.setStatus("GRADED");
        attempt.setScore((int) Math.round(score));
        attempt.setMaxScore(max);
        attempt.setPercentage(percentage);
        attempt.setPassed(percentage >= essay.getPassingScore());
        attemptRepository.save(attempt);
        return submissionView(attempt, true);
    }

    @Transactional
    public SubmissionView release(Long courseId, Long essayId, Long attemptId) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        Quiz essay = essay(courseId, essayId);
        QuizAttempt attempt = attempt(attemptId, essayId);
        if (!"GRADED".equals(attempt.getStatus())) {
            throw new ConflictException("Teacher must approve grading before release");
        }
        LocalDateTime now = LocalDateTime.now();
        List<EssayGradingResult> results = gradingResults(attemptId);
        results.forEach(result -> {
            result.setStatus(EssayGradingStatus.RELEASED);
            result.setReleasedAt(now);
            gradingRepository.save(result);
        });
        attempt.setStatus("RELEASED");
        attemptRepository.save(attempt);
        rebuildMastery(attempt.getStudent(), essay.getCourse(), now);
        classificationService.recalculate(attempt.getStudent(), essay.getCourse(), now);
        return submissionView(attempt, true);
    }

    @Transactional(readOnly = true)
    public List<SubmissionView> mySubmissions(Long courseId) {
        User student = requireStudent();
        requireEnrollment(courseId, student.getId());
        return attemptRepository.findByStudent_IdAndQuiz_Course_IdOrderByStartedAtDesc(
                        student.getId(),
                        courseId
                ).stream()
                .filter(attempt -> attempt.getQuiz().getQuizType() == QuizType.ESSAY)
                .filter(attempt -> Boolean.TRUE.equals(attempt.getValid()))
                .map(attempt -> submissionView(attempt, false))
                .toList();
    }

    private void rebuildMastery(User student, Course course, LocalDateTime now) {
        List<StudentSkillMastery> existing =
                masteryRepository.findByStudent_IdAndCourseSkill_Course_IdOrderByMasteryScoreAsc(
                        student.getId(),
                        course.getId()
                );
        Map<Long, StudentSkillMastery> masteryBySkill = existing.stream()
                .collect(Collectors.toMap(
                        mastery -> mastery.getCourseSkill().getId(),
                        Function.identity()
                ));
        existing.forEach(mastery -> {
            mastery.setMasteryScore(0.0);
            mastery.setAssessmentCount(0);
            mastery.setCorrectCount(0);
            mastery.setIncorrectCount(0);
            mastery.setLastAssessedAt(now);
        });

        List<QuizAttempt> attempts = new ArrayList<>(
                attemptRepository.findByStudent_IdAndQuiz_Course_IdOrderByStartedAtDesc(
                        student.getId(),
                        course.getId()
                )
        );
        attempts.sort(Comparator.comparing(
                this::assessmentTime,
                Comparator.nullsLast(Comparator.naturalOrder())
        ));
        Set<Long> assessedSkillIds = new LinkedHashSet<>();
        for (QuizAttempt assessedAttempt : attempts) {
            if (!Boolean.TRUE.equals(assessedAttempt.getValid())
                    || assessedAttempt.getPercentage() == null) {
                continue;
            }
            LocalDateTime assessedAt = assessmentTime(assessedAttempt);
            if (assessedAttempt.getQuiz().getQuizType() == QuizType.ESSAY) {
                if (!"RELEASED".equals(assessedAttempt.getStatus())) continue;
                applyEssayAttempt(
                        student,
                        assessedAttempt,
                        assessedAt == null ? now : assessedAt,
                        masteryBySkill,
                        assessedSkillIds
                );
            } else {
                applyMultipleChoiceAttempt(
                        student,
                        assessedAttempt,
                        assessedAt == null ? now : assessedAt,
                        masteryBySkill,
                        assessedSkillIds
                );
            }
        }

        List<StudentSkillMastery> stale = existing.stream()
                .filter(mastery -> !assessedSkillIds.contains(
                        mastery.getCourseSkill().getId()
                ))
                .toList();
        if (!stale.isEmpty()) masteryRepository.deleteAll(stale);
        if (!assessedSkillIds.isEmpty()) {
            masteryRepository.saveAll(assessedSkillIds.stream()
                    .map(masteryBySkill::get)
                    .toList());
        }
    }

    private void applyEssayAttempt(
            User student,
            QuizAttempt attempt,
            LocalDateTime assessedAt,
            Map<Long, StudentSkillMastery> masteryBySkill,
            Set<Long> assessedSkillIds
    ) {
        Map<CourseSkill, double[]> scores = new LinkedHashMap<>();
        for (EssayGradingResult result : gradingResults(attempt.getId())) {
            for (EssayCriterionGrade grade :
                    criterionGradeRepository.findByGradingResult_IdOrderByCriterion_PositionAsc(
                            result.getId())) {
                CourseSkill skill = grade.getCriterion().getCourseSkill();
                double[] score = scores.computeIfAbsent(skill, ignored -> new double[2]);
                score[0] += Optional.ofNullable(grade.getFinalScore()).orElse(0.0);
                score[1] += grade.getCriterion().getMaxPoints();
            }
        }
        scores.forEach((skill, score) -> {
            double latest = score[1] == 0 ? 0 : score[0] * 100.0 / score[1];
            applyMastery(
                    student,
                    skill,
                    latest,
                    latest >= 60 ? 1 : 0,
                    latest >= 60 ? 0 : 1,
                    assessedAt,
                    masteryBySkill,
                    assessedSkillIds
            );
        });
    }

    private void applyMultipleChoiceAttempt(
            User student,
            QuizAttempt attempt,
            LocalDateTime assessedAt,
            Map<Long, StudentSkillMastery> masteryBySkill,
            Set<Long> assessedSkillIds
    ) {
        Map<CourseSkill, int[]> stats = new LinkedHashMap<>();
        for (QuizAttemptAnswer answer : answerRepository.findByAttempt_Id(attempt.getId())) {
            CourseSkill skill = answer.getQuestion().getCourseSkill();
            if (skill == null) continue;
            int[] stat = stats.computeIfAbsent(skill, ignored -> new int[2]);
            stat[1]++;
            if (Boolean.TRUE.equals(answer.getCorrect())) stat[0]++;
        }
        stats.forEach((skill, stat) -> applyMastery(
                student,
                skill,
                stat[1] == 0 ? 0 : stat[0] * 100.0 / stat[1],
                stat[0],
                stat[1] - stat[0],
                assessedAt,
                masteryBySkill,
                assessedSkillIds
        ));
    }

    private void applyMastery(
            User student,
            CourseSkill skill,
            double latest,
            int correct,
            int incorrect,
            LocalDateTime assessedAt,
            Map<Long, StudentSkillMastery> masteryBySkill,
            Set<Long> assessedSkillIds
    ) {
        StudentSkillMastery mastery = masteryBySkill.computeIfAbsent(
                skill.getId(),
                ignored -> StudentSkillMastery.builder()
                        .student(student)
                        .courseSkill(skill)
                        .masteryScore(0.0)
                        .assessmentCount(0)
                        .correctCount(0)
                        .incorrectCount(0)
                        .lastAssessedAt(assessedAt)
                        .build()
        );
        mastery.setMasteryScore(mastery.getAssessmentCount() == 0
                ? latest
                : mastery.getMasteryScore() * 0.7 + latest * 0.3);
        mastery.setAssessmentCount(mastery.getAssessmentCount() + 1);
        mastery.setCorrectCount(mastery.getCorrectCount() + correct);
        mastery.setIncorrectCount(mastery.getIncorrectCount() + incorrect);
        mastery.setLastAssessedAt(assessedAt);
        assessedSkillIds.add(skill.getId());
    }

    private LocalDateTime assessmentTime(QuizAttempt attempt) {
        return attempt.getSubmittedAt() == null
                ? attempt.getStartedAt()
                : attempt.getSubmittedAt();
    }

    private EssayView essayView(Quiz essay, boolean teacher) {
        return new EssayView(
                essay.getId(),
                essay.getTitle(),
                essay.getStatus(),
                essay.getDurationMinutes(),
                essay.getPassingScore(),
                essay.getReviewEnabled(),
                essay.getQuestionCount(),
                essay.getAssignedStudent() == null
                        ? null : essay.getAssignedStudent().getId(),
                essay.getAssignedStudent() == null
                        ? null : essay.getAssignedStudent().getFullName(),
                essay.getLearningPath() == null
                        ? null : essay.getLearningPath().getId(),
                essay.getCreatedAt(),
                essay.getQuestions().stream().map(question -> {
                    EssayRubric rubric = rubricRepository
                            .findByQuestion_IdAndActiveTrue(question.getId())
                            .orElseThrow(() -> new NotFoundException("Essay rubric not found"));
                    List<CriterionView> criteria = criterionRepository
                            .findByRubric_IdOrderByPositionAsc(rubric.getId())
                            .stream()
                            .map(criterion -> new CriterionView(
                                    criterion.getId(),
                                    criterion.getName(),
                                    criterion.getDescription(),
                                    criterion.getCourseSkill().getId(),
                                    criterion.getCourseSkill().getName(),
                                    criterion.getMaxPoints(),
                                    criterion.getPosition()
                            ))
                            .toList();
                    return new QuestionView(
                            question.getId(),
                            question.getQuestionText(),
                            teacher ? question.getReferenceAnswer() : null,
                            question.getPoints(),
                            criteria
                    );
                }).toList()
        );
    }

    private SubmissionView submissionView(QuizAttempt attempt, boolean teacher) {
        boolean released = "RELEASED".equals(attempt.getStatus());
        boolean revealReview = teacher
                || released && Boolean.TRUE.equals(attempt.getQuiz().getReviewEnabled());
        List<AnswerView> answers = answerRepository.findByAttempt_Id(attempt.getId()).stream()
                .map(answer -> {
                    EssayGradingResult grading = gradingRepository.findByAnswer_Id(answer.getId())
                            .orElse(null);
                    GradingView gradingView = grading == null
                            || (!teacher && !released)
                            || (!teacher && !revealReview)
                            ? null
                            : gradingView(grading);
                    return new AnswerView(
                            answer.getId(),
                            answer.getQuestion().getId(),
                            answer.getQuestion().getQuestionText(),
                            revealReview ? answer.getQuestion().getReferenceAnswer() : null,
                            answer.getAnswerText(),
                            answer.getQuestion().getPoints(),
                            gradingView
                    );
                }).toList();
        return new SubmissionView(
                attempt.getId(),
                attempt.getQuiz().getId(),
                attempt.getQuiz().getTitle(),
                attempt.getStudent().getId(),
                attempt.getStudent().getFullName(),
                attempt.getStatus(),
                released ? attempt.getScore() : teacher ? attempt.getScore() : null,
                released ? attempt.getMaxScore() : teacher ? attempt.getMaxScore() : null,
                released ? attempt.getPercentage() : teacher ? attempt.getPercentage() : null,
                released ? attempt.getPassed() : teacher ? attempt.getPassed() : null,
                attempt.getDurationSeconds(),
                attempt.getStartedAt(),
                attempt.getSubmittedAt(),
                Optional.ofNullable(attempt.getAiRetryCount()).orElse(0),
                attempt.getAiQueuedAt(),
                attempt.getAiStartedAt(),
                attempt.getAiFinishedAt(),
                attempt.getAiError(),
                released,
                revealReview,
                answers
        );
    }

    private GradingView gradingView(EssayGradingResult result) {
        return new GradingView(
                result.getId(),
                result.getStatus(),
                result.getAiTotalScore(),
                result.getFinalTotalScore(),
                result.getAiOverallFeedback(),
                result.getFinalOverallFeedback(),
                result.getAiConfidence(),
                result.getModelName(),
                result.getErrorMessage(),
                Boolean.TRUE.equals(result.getPromptInjectionDetected()),
                Optional.ofNullable(result.getPromptInjectionRiskLevel()).orElse("NONE"),
                promptInjectionSignals(result.getPromptInjectionSignals()),
                result.getGradedAt(),
                result.getReviewedAt(),
                result.getReleasedAt(),
                criterionGradeRepository
                        .findByGradingResult_IdOrderByCriterion_PositionAsc(result.getId())
                        .stream()
                        .map(grade -> new CriterionGradeView(
                                grade.getId(),
                                grade.getCriterion().getId(),
                                grade.getCriterion().getName(),
                                grade.getCriterion().getDescription(),
                                grade.getCriterion().getCourseSkill().getId(),
                                grade.getCriterion().getCourseSkill().getName(),
                                grade.getCriterion().getMaxPoints(),
                                grade.getAiScore(),
                                grade.getFinalScore(),
                                grade.getAiReason(),
                                grade.getFinalReason(),
                                grade.getAiEvidence(),
                                grade.getFinalEvidence(),
                                grade.getAiImprovement(),
                                grade.getFinalImprovement(),
                                grade.getAiConfidence(),
                                grade.getTeacherNote(),
                                grade.getEdited()
                        ))
                        .toList()
        );
    }

    private List<String> promptInjectionSignals(String value) {
        if (value == null || value.isBlank()) return List.of();
        try {
            return objectMapper.readValue(
                    value,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, String.class)
            );
        } catch (JsonProcessingException ignored) {
            return List.of("UNKNOWN");
        }
    }

    private List<EssayGradingResult> gradingResults(Long attemptId) {
        return answerRepository.findByAttempt_Id(attemptId).stream()
                .map(answer -> gradingRepository.findByAnswer_Id(answer.getId())
                        .orElseThrow(() -> new NotFoundException("Essay grading not found")))
                .toList();
    }

    private boolean isEdited(EssayCriterionGrade grade) {
        return Math.abs(grade.getFinalScore() - grade.getAiScore()) > 0.0001
                || !Objects.equals(grade.getFinalReason(), grade.getAiReason())
                || !Objects.equals(grade.getFinalEvidence(), grade.getAiEvidence())
                || !Objects.equals(grade.getFinalImprovement(), grade.getAiImprovement())
                || grade.getTeacherNote() != null;
    }

    private String snapshot(
            EssayGradingResult result,
            List<EssayCriterionGrade> grades
    ) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                    "overallFeedback", Optional.ofNullable(
                            result.getFinalOverallFeedback()).orElse(""),
                    "totalScore", Optional.ofNullable(result.getFinalTotalScore()).orElse(0.0),
                    "criteria", grades.stream().map(grade -> Map.of(
                            "id", grade.getId(),
                            "score", grade.getFinalScore(),
                            "reason", Optional.ofNullable(grade.getFinalReason()).orElse(""),
                            "evidence", Optional.ofNullable(grade.getFinalEvidence()).orElse(""),
                            "improvement", Optional.ofNullable(
                                    grade.getFinalImprovement()).orElse(""),
                            "teacherNote", Optional.ofNullable(
                                    grade.getTeacherNote()).orElse("")
                    )).toList()
            ));
        } catch (JsonProcessingException error) {
            throw new ConflictException("Unable to record grading revision");
        }
    }

    private QuestionInput toQuestionInput(
            GeneratedQuestion generated,
            AiQuestionDraft teacherDraft,
            Map<Long, CourseSkill> skillsById
    ) {
        String text = clean(generated.text());
        String referenceAnswer = clean(generated.referenceAnswer());
        if (teacherDraft != null) {
            text = nonBlank(teacherDraft.text(), text);
            referenceAnswer = nonBlank(
                    teacherDraft.referenceAnswer(), referenceAnswer);
        }
        if (text == null || referenceAnswer == null) {
            throw new ConflictException(
                    "AI returned a question without text or reference answer");
        }
        List<GeneratedCriterion> aiCriteria = Optional
                .ofNullable(generated.criteria()).orElse(List.of());
        if (aiCriteria.isEmpty()) {
            throw new ConflictException("AI returned a question without rubric");
        }

        List<AiCriterionDraft> suppliedCriteria = teacherDraft == null
                ? List.of()
                : Optional.ofNullable(teacherDraft.criteria()).orElse(List.of())
                        .stream()
                        .filter(this::hasTeacherRubricContent)
                        .toList();
        List<CriterionInput> criteria = new ArrayList<>();
        if (suppliedCriteria.isEmpty()) {
            for (GeneratedCriterion criterion : aiCriteria) {
                criteria.add(toCriterionInput(criterion, null, skillsById));
            }
        } else {
            if (aiCriteria.size() < suppliedCriteria.size()) {
                throw new ConflictException(
                        "AI omitted a teacher-provided rubric criterion");
            }
            for (int index = 0; index < suppliedCriteria.size(); index++) {
                criteria.add(toCriterionInput(
                        aiCriteria.get(index), suppliedCriteria.get(index), skillsById));
            }
        }
        int totalPoints = criteria.stream()
                .mapToInt(CriterionInput::maxPoints).sum();
        if (totalPoints > 100) {
            throw new ConflictException(
                    "AI rubric points exceed 100 for one essay question");
        }
        return new QuestionInput(text, referenceAnswer, criteria);
    }

    private CriterionInput toCriterionInput(
            GeneratedCriterion generated,
            AiCriterionDraft teacherDraft,
            Map<Long, CourseSkill> skillsById
    ) {
        String name = clean(generated.name());
        String description = clean(generated.description());
        Long skillId = generated.skillId();
        Integer maxPoints = generated.maxPoints();
        if (teacherDraft != null) {
            name = nonBlank(teacherDraft.name(), name);
            description = nonBlank(teacherDraft.description(), description);
            skillId = teacherDraft.skillId() == null
                    ? skillId : teacherDraft.skillId();
            maxPoints = teacherDraft.maxPoints() == null
                    ? maxPoints : teacherDraft.maxPoints();
        }
        if (name == null || description == null || skillId == null
                || maxPoints == null || maxPoints < 1 || maxPoints > 100) {
            throw new ConflictException("AI returned an invalid rubric criterion");
        }
        if (!skillsById.containsKey(skillId)) {
            throw new ConflictException(
                    "AI rubric references a skill outside this course");
        }
        return new CriterionInput(name, description, skillId, maxPoints);
    }

    private boolean hasTeacherRubricContent(AiCriterionDraft criterion) {
        return criterion != null
                && (clean(criterion.name()) != null
                || clean(criterion.description()) != null);
    }

    private void validateTeacherDraftSkills(
            List<AiQuestionDraft> questions,
            Map<Long, CourseSkill> skillsById
    ) {
        questions.stream()
                .flatMap(question -> Optional.ofNullable(question.criteria())
                        .orElse(List.of()).stream())
                .map(AiCriterionDraft::skillId)
                .filter(Objects::nonNull)
                .filter(skillId -> !skillsById.containsKey(skillId))
                .findFirst()
                .ifPresent(skillId -> {
                    throw new ForbiddenException(
                            "Teacher rubric skill does not belong to this course");
                });
    }

    private List<CourseLesson> resolveScopeLessons(
            Long courseId,
            String rawScope,
            Long scopeId
    ) {
        String scope = rawScope.trim().toUpperCase(Locale.ROOT);
        if ("LESSON".equals(scope)) {
            if (scopeId == null) {
                throw new ConflictException("scopeId is required for LESSON");
            }
            CourseLesson lesson = lessonRepository.findById(scopeId)
                    .orElseThrow(() -> new NotFoundException("Lesson not found"));
            if (!lesson.getModule().getCourse().getId().equals(courseId)) {
                throw new ForbiddenException(
                        "Lesson does not belong to this course");
            }
            return List.of(lesson);
        }
        if ("MODULE".equals(scope)) {
            if (scopeId == null) {
                throw new ConflictException("scopeId is required for MODULE");
            }
            CourseModule module = moduleRepository.findById(scopeId)
                    .orElseThrow(() -> new NotFoundException("Module not found"));
            if (!module.getCourse().getId().equals(courseId)) {
                throw new ForbiddenException(
                        "Module does not belong to this course");
            }
            return lessonRepository.findByModule_IdOrderByPositionAsc(scopeId);
        }
        if ("COURSE".equals(scope)) {
            return moduleRepository.findByCourse_IdOrderByPositionAsc(courseId)
                    .stream()
                    .flatMap(module -> lessonRepository
                            .findByModule_IdOrderByPositionAsc(module.getId())
                            .stream())
                    .toList();
        }
        throw new ConflictException("scopeType must be LESSON, MODULE or COURSE");
    }

    private List<GenerationChunk> lessonChunks(List<CourseLesson> lessons) {
        final int maxChunks = 80;
        final int maxCharacters = 240_000;
        List<GenerationChunk> chunks = new ArrayList<>();
        int characters = 0;
        for (CourseLesson lesson : lessons) {
            if (chunks.size() >= maxChunks || characters >= maxCharacters) break;
            if (lesson.getContentType() == LessonContentType.TEXT
                    && clean(lesson.getContentText()) != null) {
                String content = "Lesson: " + lesson.getTitle() + "\n"
                        + lesson.getContentText().trim();
                String limited = content.substring(
                        0, Math.min(content.length(), maxCharacters - characters));
                chunks.add(new GenerationChunk(
                        chunks.size(), limited, limited.length()));
                characters += limited.length();
            }
            if (lesson.getDocument() == null) continue;
            for (DocumentChunk documentChunk : chunkRepository
                    .findByDocument_IdOrderByChunkIndexAsc(
                            lesson.getDocument().getId())) {
                if (chunks.size() >= maxChunks || characters >= maxCharacters) break;
                String content = clean(documentChunk.getChunkText());
                if (content == null) continue;
                int remaining = maxCharacters - characters;
                String limited = content.substring(
                        0, Math.min(content.length(), remaining));
                chunks.add(new GenerationChunk(
                        chunks.size(), limited, limited.length()));
                characters += limited.length();
            }
        }
        return chunks;
    }

    private String scopeLabel(String rawScope, List<CourseLesson> lessons) {
        String scope = rawScope.trim().toUpperCase(Locale.ROOT);
        if ("LESSON".equals(scope) && !lessons.isEmpty()) {
            return "Lesson: " + lessons.get(0).getTitle();
        }
        if ("MODULE".equals(scope) && !lessons.isEmpty()) {
            return "Module: " + lessons.get(0).getModule().getTitle();
        }
        return "Toàn bộ Course";
    }

    private Quiz essay(Long courseId, Long essayId) {
        Quiz quiz = quizRepository.findById(essayId)
                .orElseThrow(() -> new NotFoundException("Essay not found"));
        if (quiz.getCourse() == null || !quiz.getCourse().getId().equals(courseId)
                || quiz.getQuizType() != QuizType.ESSAY) {
            throw new NotFoundException("Essay not found in this course");
        }
        return quiz;
    }

    private QuizAttempt ownedAttempt(Long attemptId, Long essayId, Long studentId) {
        QuizAttempt attempt = attempt(attemptId, essayId);
        if (!attempt.getStudent().getId().equals(studentId)) {
            throw new ForbiddenException("Essay attempt does not belong to this student");
        }
        return attempt;
    }

    private QuizAttempt attempt(Long attemptId, Long essayId) {
        QuizAttempt attempt = attemptIncludingInvalid(attemptId, essayId);
        if (!Boolean.TRUE.equals(attempt.getValid())) {
            throw new ConflictException("This essay attempt was invalidated by the teacher");
        }
        return attempt;
    }

    private QuizAttempt attemptIncludingInvalid(Long attemptId, Long essayId) {
        QuizAttempt attempt = attemptRepository.findById(attemptId)
                .orElseThrow(() -> new NotFoundException("Essay submission not found"));
        if (!attempt.getQuiz().getId().equals(essayId)
                || attempt.getQuiz().getQuizType() != QuizType.ESSAY) {
            throw new NotFoundException("Essay submission not found");
        }
        return attempt;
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
        )) throw new ForbiddenException("You are not enrolled in this course");
    }

    private User assignedStudent(Long courseId, Long studentId) {
        if (studentId == null) return null;
        CourseEnrollment enrollment = enrollmentRepository
                .findByCourse_IdAndLearner_Id(courseId, studentId)
                .filter(value -> value.getStatus() != EnrollmentStatus.REMOVED)
                .orElseThrow(() -> new NotFoundException(
                        "Assigned student is not enrolled in this course"
                ));
        return enrollment.getLearner();
    }

    private LearningPath learningPath(
            Long courseId,
            Long pathId,
            User assignedStudent
    ) {
        if (pathId == null) return null;
        LearningPath path = learningPathRepository.findById(pathId)
                .filter(value -> value.getCourse().getId().equals(courseId))
                .orElseThrow(() -> new NotFoundException("Learning path not found"));
        if (assignedStudent == null
                || !path.getStudent().getId().equals(assignedStudent.getId())) {
            throw new ConflictException(
                    "Learning path and assigned student must match"
            );
        }
        return path;
    }

    private User requireTeacher() {
        User user = currentUserService.getCurrentUser();
        if (user.getRole() != UserRole.TEACHER) {
            throw new ForbiddenException("Teacher role required");
        }
        return user;
    }

    private User requireStudent() {
        User user = currentUserService.getCurrentUser();
        if (user.getRole() != UserRole.USER) {
            throw new ForbiddenException("Student role required");
        }
        return user;
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String nonBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static double orZero(Double value) {
        return value == null ? 0 : Math.max(0, Math.min(value, 1));
    }

    private static boolean canQueue(String status) {
        return "SUBMITTED".equals(status) || "AI_FAILED".equals(status);
    }
}
