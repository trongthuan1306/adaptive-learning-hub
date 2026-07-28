package com.aistudyhub.backend.service;

import com.aistudyhub.backend.dto.coursequiz.CourseQuizDtos.*;
import com.aistudyhub.backend.dto.python.*;
import com.aistudyhub.backend.entity.*;
import com.aistudyhub.backend.enums.*;
import com.aistudyhub.backend.exception.*;
import com.aistudyhub.backend.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.client.RestTemplate;

import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CourseQuizService {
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
    private final QuizOptionRepository optionRepository;
    private final QuizAttemptRepository attemptRepository;
    private final QuizAttemptAnswerRepository answerRepository;
    private final StudentSkillMasteryRepository masteryRepository;
    private final StudentClassificationService classificationService;
    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${ai.service.base-url}")
    private String aiServiceBaseUrl;

    @Transactional
    public QuizView createManual(Long courseId, CreateRequest request) {
        User teacher = requireTeacher();
        Course course = ownedCourse(courseId, teacher);
        validateQuestions(courseId, request.questions());
        User assignedStudent = assignedStudent(courseId, request.assignedStudentId());
        LearningPath learningPath = learningPath(
                courseId, request.learningPathId(), assignedStudent);
        Quiz quiz = quizRepository.save(Quiz.builder()
                .course(course).user(teacher).assignedStudent(assignedStudent)
                .learningPath(learningPath)
                .title(request.title().trim())
                .difficulty(QuizDifficulty.MEDIUM).quizType(QuizType.MULTIPLE_CHOICE)
                .questionCount(request.questions().size()).status("DRAFT")
                .durationMinutes(orDefault(request.durationMinutes(), 30))
                .passingScore(orDefault(request.passingScore(), 60)).build());
        List<QuizQuestion> questions = new ArrayList<>();
        for (int i = 0; i < request.questions().size(); i++) {
            QuestionInput input = request.questions().get(i);
            CourseSkill skill = skillRepository.findById(input.skillId()).orElseThrow(
                    () -> new NotFoundException("Skill not found"));
            QuizQuestion question = questionRepository.save(QuizQuestion.builder()
                    .quiz(quiz).questionText(input.text().trim())
                    .explanation(clean(input.explanation())).questionOrder(i + 1)
                    .courseSkill(skill).points(orDefault(input.points(), 1)).build());
            List<QuizOption> options = new ArrayList<>();
            for (int j = 0; j < 4; j++) {
                OptionInput option = input.options().get(j);
                options.add(optionRepository.save(QuizOption.builder().question(question)
                        .optionText(option.text().trim()).isCorrect(option.correct())
                        .optionOrder(j + 1).build()));
            }
            question.setOptions(options);
            questions.add(question);
        }
        quiz.setQuestions(questions);
        return view(quiz, true);
    }

    @Transactional
    public QuizView createWithAi(Long courseId, AiCreateRequest request) {
        User teacher = requireTeacher();
        Course course = ownedCourse(courseId, teacher);
        List<CourseSkill> skills = skillRepository.findByCourse_IdAndStatusOrderByNameAsc(
                courseId, CourseSkillStatus.ACTIVE);
        if (skills.isEmpty()) throw new ConflictException("Create course skills before generating a quiz");
        List<CourseLesson> lessons = resolveScopeLessons(courseId, request);
        List<PythonQuizChunk> pythonChunks = new ArrayList<>();
        int totalLength = 0;
        for (CourseLesson lesson : lessons) {
            if (pythonChunks.size() >= 80) break;
            if (lesson.getContentType() == LessonContentType.TEXT
                    && lesson.getContentText() != null
                    && !lesson.getContentText().isBlank()) {
                String text = lesson.getContentText();
                pythonChunks.add(PythonQuizChunk.builder()
                        .chunkIndex(pythonChunks.size()).chunkText(text)
                        .textLength(text.length()).build());
                totalLength += text.length();
            }
            if (lesson.getDocument() != null) {
                for (DocumentChunk chunk : chunkRepository
                        .findByDocument_IdOrderByChunkIndexAsc(lesson.getDocument().getId())) {
                    if (pythonChunks.size() >= 80) break;
                    pythonChunks.add(PythonQuizChunk.builder()
                            .chunkIndex(pythonChunks.size())
                            .chunkText(chunk.getChunkText())
                            .textLength(chunk.getTextLength()).build());
                    totalLength += chunk.getTextLength() == null ? 0 : chunk.getTextLength();
                }
            }
        }
        if (pythonChunks.isEmpty())
            throw new ConflictException("Selected scope has no AI-ready lesson content");
        int count = orDefault(request.questionCount(), 5);
        QuizDifficulty difficulty;
        try {
            difficulty = QuizDifficulty.valueOf(
                    request.difficulty() == null ? "MEDIUM" : request.difficulty().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException error) {
            throw new ConflictException("Difficulty must be EASY, MEDIUM or HARD");
        }
        PythonQuizRequest aiRequest = PythonQuizRequest.builder()
                .documentId(courseId).documentTitle(course.getTitle() + " - " + request.scopeType())
                .questionCount(count).difficulty(difficulty).quizType(QuizType.MULTIPLE_CHOICE)
                .totalChunks(pythonChunks.size()).totalTextLength(totalLength).chunks(pythonChunks).build();
        PythonQuizResponse aiResponse;
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            aiResponse = restTemplate.postForEntity(aiServiceBaseUrl + "/quiz",
                    new HttpEntity<>(aiRequest, headers), PythonQuizResponse.class).getBody();
        } catch (Exception error) {
            throw new ConflictException("AI quiz generation failed: " + error.getMessage());
        }
        if (aiResponse == null || aiResponse.getQuestions() == null || aiResponse.getQuestions().isEmpty())
            throw new ConflictException("AI returned no quiz questions");
        List<QuestionInput> generated = new ArrayList<>();
        for (PythonQuizQuestion question : aiResponse.getQuestions().stream().limit(count).toList()) {
            if (question.getOptions() == null || question.getOptions().size() != 4
                    || question.getOptions().stream().filter(o -> Boolean.TRUE.equals(o.getIsCorrect())).count() != 1)
                throw new ConflictException("AI returned an invalid four-option question");
            CourseSkill skill = closestSkill(skills, question);
            generated.add(new QuestionInput(question.getQuestionText(), question.getExplanation(), skill.getId(), 1,
                    question.getOptions().stream().map(o ->
                            new OptionInput(o.getOptionText(), Boolean.TRUE.equals(o.getIsCorrect()))).toList()));
        }
        String title = aiResponse.getTitle() == null || aiResponse.getTitle().isBlank()
                ? "AI Quiz - " + course.getTitle() : aiResponse.getTitle();
        return createManual(courseId, new CreateRequest(
                title,
                30,
                60,
                request.assignedStudentId(),
                request.learningPathId(),
                generated
        ));
    }

    @Transactional
    public QuizView publish(Long courseId, Long quizId) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        Quiz quiz = courseQuiz(courseId, quizId);
        quiz.setStatus("PUBLISHED");
        return view(quizRepository.save(quiz), true);
    }

    @Transactional
    public QuizView updateDraft(
            Long courseId,
            Long quizId,
            UpdateRequest request
    ) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        Quiz quiz = courseQuiz(courseId, quizId);
        if (!"DRAFT".equals(quiz.getStatus())) {
            throw new ConflictException("Only a draft quiz can be edited");
        }
        if (attemptRepository.existsByQuiz_IdAndStudent_IdAndValidTrue(
                quizId,
                quiz.getAssignedStudent() == null
                        ? -1L : quiz.getAssignedStudent().getId()
        )) {
            throw new ConflictException("A quiz with an attempt cannot be edited");
        }
        validateQuestions(courseId, request.questions());
        if (quiz.getQuestions().size() != request.questions().size()) {
            throw new ConflictException(
                    "Question count cannot be changed after generation"
            );
        }
        quiz.setTitle(request.title().trim());
        quiz.setDurationMinutes(orDefault(request.durationMinutes(), 30));
        quiz.setPassingScore(orDefault(request.passingScore(), 60));
        for (int index = 0; index < request.questions().size(); index++) {
            QuestionInput input = request.questions().get(index);
            QuizQuestion question = quiz.getQuestions().get(index);
            if (question.getOptions().size() != input.options().size()) {
                throw new ConflictException("Option count cannot be changed");
            }
            CourseSkill skill = skillRepository.findById(input.skillId())
                    .orElseThrow(() -> new NotFoundException("Skill not found"));
            question.setQuestionText(input.text().trim());
            question.setExplanation(clean(input.explanation()));
            question.setCourseSkill(skill);
            question.setPoints(orDefault(input.points(), 1));
            for (int optionIndex = 0;
                 optionIndex < input.options().size();
                 optionIndex++) {
                OptionInput optionInput = input.options().get(optionIndex);
                QuizOption option = question.getOptions().get(optionIndex);
                option.setOptionText(optionInput.text().trim());
                option.setIsCorrect(optionInput.correct());
            }
        }
        quizRepository.save(quiz);
        return view(quiz, true);
    }

    @Transactional
    public void deleteDraft(Long courseId, Long quizId) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        Quiz quiz = courseQuiz(courseId, quizId);
        if (!"DRAFT".equals(quiz.getStatus())) {
            throw new ConflictException("Only a draft quiz can be deleted");
        }
        if (quiz.getLearningPath() != null) {
            throw new ConflictException(
                    "A learning-path quiz can only be removed with its draft path"
            );
        }
        quizRepository.delete(quiz);
    }

    @Transactional
    public QuizView setReviewEnabled(Long courseId, Long quizId, boolean enabled) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        Quiz quiz = courseQuiz(courseId, quizId);
        quiz.setReviewEnabled(enabled);
        return view(quizRepository.save(quiz), true);
    }

    @Transactional(readOnly = true)
    public List<QuizView> list(Long courseId) {
        User user = currentUserService.getCurrentUser();
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new NotFoundException("Course not found"));
        boolean teacher = course.getTeacher().getId().equals(user.getId());
        if (!teacher) requireEnrollment(courseId, user.getId());
        return quizRepository.findByCourse_IdOrderByCreatedAtDesc(courseId).stream()
                .filter(q -> q.getQuizType() == QuizType.MULTIPLE_CHOICE)
                .filter(q -> teacher || "PUBLISHED".equals(q.getStatus()))
                .filter(q -> teacher
                        || q.getAssignedStudent() == null
                        || q.getAssignedStudent().getId().equals(user.getId()))
                .map(q -> view(q, teacher, !teacher
                        && attemptRepository.existsByQuiz_IdAndStudent_IdAndValidTrue(
                        q.getId(), user.getId())))
                .toList();
    }

    @Transactional
    public StartResponse start(Long courseId, Long quizId) {
        User student = requireStudent();
        requireEnrollment(courseId, student.getId());
        Quiz quiz = courseQuiz(courseId, quizId);
        requireQuizAssignment(quiz, student);
        if (quiz.getQuizType() != QuizType.MULTIPLE_CHOICE)
            throw new NotFoundException("Multiple-choice test not found");
        if (!"PUBLISHED".equals(quiz.getStatus())) throw new ForbiddenException("Quiz is not published");
        if (attemptRepository.existsByQuiz_IdAndStudent_IdAndValidTrue(quizId, student.getId()))
            throw new ConflictException(
                    "You have already used your only attempt. Ask the teacher to allow a retake");
        LocalDateTime started = LocalDateTime.now();
        QuizAttempt attempt = attemptRepository.save(QuizAttempt.builder()
                .quiz(quiz).student(student).status("IN_PROGRESS").startedAt(started)
                .valid(true).build());
        return new StartResponse(attempt.getId(), started,
                started.plusMinutes(quiz.getDurationMinutes()), view(quiz, false));
    }

    @Transactional
    public AttemptResult submit(Long courseId, Long quizId, Long attemptId, SubmitRequest request) {
        User student = requireStudent();
        Quiz quiz = courseQuiz(courseId, quizId);
        QuizAttempt attempt = attemptRepository.findById(attemptId)
                .orElseThrow(() -> new NotFoundException("Attempt not found"));
        if (!attempt.getQuiz().getId().equals(quizId) || !attempt.getStudent().getId().equals(student.getId()))
            throw new ForbiddenException("Attempt does not belong to this student and quiz");
        if (!Boolean.TRUE.equals(attempt.getValid()))
            throw new ConflictException("This attempt was invalidated by the teacher");
        if (!"IN_PROGRESS".equals(attempt.getStatus())) throw new ConflictException("Attempt already submitted");
        Map<Long, Long> selections = request.answers().stream()
                .collect(Collectors.toMap(AnswerInput::questionId, a -> a.optionId() == null ? -1L : a.optionId(), (a,b) -> b));
        int score = 0, max = 0;
        Map<CourseSkill, int[]> skillStats = new LinkedHashMap<>();
        for (QuizQuestion question : quiz.getQuestions()) {
            max += question.getPoints();
            Long selectedId = selections.getOrDefault(question.getId(), -1L);
            QuizOption selected = question.getOptions().stream()
                    .filter(o -> o.getId().equals(selectedId)).findFirst().orElse(null);
            boolean correct = selected != null && Boolean.TRUE.equals(selected.getIsCorrect());
            if (correct) score += question.getPoints();
            answerRepository.save(QuizAttemptAnswer.builder().attempt(attempt).question(question)
                    .selectedOption(selected).correct(correct)
                    .awardedPoints(correct ? question.getPoints() : 0).build());
            if (question.getCourseSkill() != null) {
                int[] stat = skillStats.computeIfAbsent(question.getCourseSkill(), k -> new int[2]);
                stat[1]++;
                if (correct) stat[0]++;
            }
        }
        LocalDateTime now = LocalDateTime.now();
        double percentage = max == 0 ? 0 : score * 100.0 / max;
        attempt.setStatus(now.isAfter(attempt.getStartedAt().plusMinutes(quiz.getDurationMinutes()))
                ? "AUTO_SUBMITTED" : "SUBMITTED");
        attempt.setSubmittedAt(now);
        attempt.setDurationSeconds((int) Duration.between(attempt.getStartedAt(), now).getSeconds());
        attempt.setScore(score); attempt.setMaxScore(max); attempt.setPercentage(percentage);
        attempt.setPassed(percentage >= quiz.getPassingScore());
        attemptRepository.save(attempt);
        updateMastery(student, skillStats, now);
        classificationService.recalculate(student, quiz.getCourse(), now);
        return result(attempt, skillStats, Boolean.TRUE.equals(quiz.getReviewEnabled()));
    }

    @Transactional
    public void cancel(Long courseId, Long quizId, Long attemptId) {
        User student = requireStudent();
        courseQuiz(courseId, quizId);
        QuizAttempt attempt = attemptRepository.findById(attemptId)
                .orElseThrow(() -> new NotFoundException("Attempt not found"));
        if (!attempt.getQuiz().getId().equals(quizId)
                || !attempt.getStudent().getId().equals(student.getId()))
            throw new ForbiddenException("Attempt does not belong to this student and quiz");
        if (!Boolean.TRUE.equals(attempt.getValid()))
            throw new ConflictException("This attempt was invalidated by the teacher");
        if (!"IN_PROGRESS".equals(attempt.getStatus())) return;
        LocalDateTime now = LocalDateTime.now();
        attempt.setStatus("CANCELLED");
        attempt.setSubmittedAt(now);
        attempt.setDurationSeconds((int) Duration.between(attempt.getStartedAt(), now).getSeconds());
        attemptRepository.save(attempt);
    }

    @Transactional
    public void resetAttempt(Long courseId, Long quizId, Long attemptId) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        Quiz quiz = courseQuiz(courseId, quizId);
        if (quiz.getQuizType() != QuizType.MULTIPLE_CHOICE)
            throw new NotFoundException("Multiple-choice test not found");
        QuizAttempt attempt = attemptRepository.findById(attemptId)
                .orElseThrow(() -> new NotFoundException("Attempt not found"));
        if (!attempt.getQuiz().getId().equals(quizId))
            throw new NotFoundException("Attempt not found in this test");
        if (!Boolean.TRUE.equals(attempt.getValid())) return;
        attempt.setValid(false);
        attempt.setStatus("INVALIDATED");
        attempt.setInvalidatedAt(LocalDateTime.now());
        attempt.setInvalidatedBy(teacher);
        attemptRepository.save(attempt);
        classificationService.recalculate(attempt.getStudent(), quiz.getCourse(), LocalDateTime.now());
    }

    @Transactional(readOnly = true)
    public List<AttemptStatusView> attemptStatuses(Long courseId, Long quizId) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        Quiz quiz = courseQuiz(courseId, quizId);
        if (quiz.getQuizType() != QuizType.MULTIPLE_CHOICE)
            throw new NotFoundException("Multiple-choice test not found");
        return enrollmentRepository.findByCourse_IdAndStatusNotOrderByEnrolledAtAsc(
                        courseId, EnrollmentStatus.REMOVED).stream()
                .filter(enrollment -> quiz.getAssignedStudent() == null
                        || quiz.getAssignedStudent().getId().equals(
                                enrollment.getLearner().getId()
                        ))
                .map(enrollment -> {
                    User student = enrollment.getLearner();
                    QuizAttempt latest = attemptRepository
                            .findByQuiz_IdAndStudent_IdAndValidTrueOrderByStartedAtDesc(
                                    quizId, student.getId())
                            .stream().findFirst().orElse(null);
                    return latest == null
                            ? new AttemptStatusView(student.getId(), student.getFullName(),
                            student.getEmail(), null, "NOT_STARTED", null, null, null, false)
                            : new AttemptStatusView(student.getId(), student.getFullName(),
                            student.getEmail(), latest.getId(), latest.getStatus(),
                            latest.getPercentage(), latest.getStartedAt(), latest.getSubmittedAt(), true);
                }).toList();
    }

    @Transactional(readOnly = true)
    public List<AttemptResult> results(Long courseId, Long quizId) {
        User teacher = requireTeacher();
        ownedCourse(courseId, teacher);
        courseQuiz(courseId, quizId);
        return attemptRepository.findByQuiz_IdOrderBySubmittedAtDesc(quizId).stream()
                .filter(a -> Boolean.TRUE.equals(a.getValid()))
                .filter(a -> a.getPercentage() != null)
                .map(a -> result(a, statsFromAnswers(a), true)).toList();
    }

    @Transactional(readOnly = true)
    public List<AttemptResult> studentHistory(Long courseId) {
        User student = requireStudent();
        requireEnrollment(courseId, student.getId());
        return attemptRepository.findByStudent_IdAndQuiz_Course_IdOrderByStartedAtDesc(
                        student.getId(), courseId).stream()
                .filter(a -> a.getQuiz().getQuizType() == QuizType.MULTIPLE_CHOICE)
                .filter(a -> Boolean.TRUE.equals(a.getValid()))
                .filter(a -> a.getPercentage() != null)
                .map(a -> result(a, statsFromAnswers(a),
                        Boolean.TRUE.equals(a.getQuiz().getReviewEnabled())))
                .toList();
    }

    private void updateMastery(User student, Map<CourseSkill, int[]> stats, LocalDateTime now) {
        stats.forEach((skill, stat) -> {
            double latest = stat[1] == 0 ? 0 : stat[0] * 100.0 / stat[1];
            StudentSkillMastery mastery = masteryRepository
                    .findByStudent_IdAndCourseSkill_Id(student.getId(), skill.getId())
                    .orElse(StudentSkillMastery.builder().student(student).courseSkill(skill)
                            .masteryScore(latest).assessmentCount(0).correctCount(0).incorrectCount(0).build());
            mastery.setMasteryScore(mastery.getAssessmentCount() == 0 ? latest
                    : mastery.getMasteryScore() * 0.7 + latest * 0.3);
            mastery.setAssessmentCount(mastery.getAssessmentCount() + 1);
            mastery.setCorrectCount(mastery.getCorrectCount() + stat[0]);
            mastery.setIncorrectCount(mastery.getIncorrectCount() + stat[1] - stat[0]);
            mastery.setLastAssessedAt(now);
            masteryRepository.save(mastery);
        });
    }

    private Map<CourseSkill, int[]> statsFromAnswers(QuizAttempt attempt) {
        Map<CourseSkill, int[]> stats = new LinkedHashMap<>();
        answerRepository.findByAttempt_Id(attempt.getId()).stream()
                .forEach(a -> {
                    CourseSkill skill = a.getQuestion().getCourseSkill();
                    if (skill != null) {
                        int[] stat = stats.computeIfAbsent(skill, k -> new int[2]);
                        stat[1]++; if (a.getCorrect()) stat[0]++;
                    }
                });
        return stats;
    }

    private AttemptResult result(
            QuizAttempt attempt,
            Map<CourseSkill, int[]> stats,
            boolean revealReview
    ) {
        List<SkillResult> skills = stats.entrySet().stream().map(e -> {
            double value = e.getValue()[1] == 0 ? 0 : e.getValue()[0] * 100.0 / e.getValue()[1];
            return new SkillResult(e.getKey().getId(), e.getKey().getName(), e.getValue()[0],
                    e.getValue()[1], value, classify(value));
        }).toList();
        List<AnswerReview> reviews = revealReview
                ? answerRepository.findByAttempt_Id(attempt.getId()).stream().map(answer -> {
                    QuizOption correctOption = answer.getQuestion().getOptions().stream()
                            .filter(option -> Boolean.TRUE.equals(option.getIsCorrect()))
                            .findFirst().orElse(null);
                    return new AnswerReview(
                            answer.getQuestion().getId(),
                            answer.getQuestion().getQuestionText(),
                            answer.getSelectedOption() == null ? null : answer.getSelectedOption().getId(),
                            answer.getSelectedOption() == null ? null : answer.getSelectedOption().getOptionText(),
                            correctOption == null ? null : correctOption.getId(),
                            correctOption == null ? null : correctOption.getOptionText(),
                            Boolean.TRUE.equals(answer.getCorrect()),
                            answer.getQuestion().getExplanation(),
                            answer.getQuestion().getCourseSkill() == null
                                    ? null : answer.getQuestion().getCourseSkill().getName()
                    );
                }).toList()
                : List.of();
        return new AttemptResult(attempt.getId(), attempt.getQuiz().getId(),
                attempt.getStudent().getId(), attempt.getStudent().getFullName(),
                attempt.getScore(), attempt.getMaxScore(), attempt.getPercentage(), Boolean.TRUE.equals(attempt.getPassed()),
                attempt.getDurationSeconds(), attempt.getSubmittedAt(), revealReview, skills, reviews);
    }

    private QuizView view(Quiz quiz, boolean revealAnswers) {
        return view(quiz, revealAnswers, false);
    }

    private QuizView view(Quiz quiz, boolean revealAnswers, boolean attemptUsed) {
        List<QuestionView> questions = quiz.getQuestions().stream().map(q ->
                new QuestionView(q.getId(), q.getQuestionText(), revealAnswers ? q.getExplanation() : null,
                        q.getCourseSkill() == null ? null : q.getCourseSkill().getId(),
                        q.getCourseSkill() == null ? null : q.getCourseSkill().getName(), q.getPoints(),
                        q.getOptions().stream().map(o -> new OptionView(
                                o.getId(), o.getOptionText(),
                                revealAnswers ? o.getIsCorrect() : null)).toList())
        ).toList();
        return new QuizView(quiz.getId(), quiz.getCourse().getId(), quiz.getTitle(), quiz.getStatus(),
                quiz.getDurationMinutes(), quiz.getPassingScore(),
                Boolean.TRUE.equals(quiz.getReviewEnabled()), quiz.getQuestionCount(),
                attemptUsed,
                quiz.getAssignedStudent() == null ? null : quiz.getAssignedStudent().getId(),
                quiz.getAssignedStudent() == null ? null : quiz.getAssignedStudent().getFullName(),
                quiz.getLearningPath() == null ? null : quiz.getLearningPath().getId(),
                quiz.getCreatedAt(), questions);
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

    private void requireQuizAssignment(Quiz quiz, User student) {
        if (quiz.getAssignedStudent() != null
                && !quiz.getAssignedStudent().getId().equals(student.getId())) {
            throw new ForbiddenException("This quiz is assigned to another student");
        }
    }

    private void validateQuestions(Long courseId, List<QuestionInput> questions) {
        for (QuestionInput q : questions) {
            if (q.options().stream().filter(OptionInput::correct).count() != 1)
                throw new ConflictException("Each question must have exactly one correct answer");
            CourseSkill skill = skillRepository.findById(q.skillId())
                    .orElseThrow(() -> new NotFoundException("Skill not found"));
            if (!skill.getCourse().getId().equals(courseId))
                throw new ForbiddenException("Question skill does not belong to this course");
        }
    }
    private List<CourseLesson> resolveScopeLessons(Long courseId, AiCreateRequest request) {
        String scope = request.scopeType().toUpperCase(Locale.ROOT);
        if ("LESSON".equals(scope)) {
            CourseLesson lesson = lessonRepository.findById(Optional.ofNullable(request.scopeId())
                    .orElseThrow(() -> new ConflictException("scopeId is required for LESSON")))
                    .orElseThrow(() -> new NotFoundException("Lesson not found"));
            if (!lesson.getModule().getCourse().getId().equals(courseId))
                throw new ForbiddenException("Lesson does not belong to this course");
            return List.of(lesson);
        }
        if ("MODULE".equals(scope)) {
            CourseModule module = moduleRepository.findById(Optional.ofNullable(request.scopeId())
                    .orElseThrow(() -> new ConflictException("scopeId is required for MODULE")))
                    .orElseThrow(() -> new NotFoundException("Module not found"));
            if (!module.getCourse().getId().equals(courseId))
                throw new ForbiddenException("Module does not belong to this course");
            return lessonRepository.findByModule_IdOrderByPositionAsc(module.getId());
        }
        if ("COURSE".equals(scope))
            return moduleRepository.findByCourse_IdOrderByPositionAsc(courseId).stream()
                    .flatMap(m -> lessonRepository.findByModule_IdOrderByPositionAsc(m.getId()).stream()).toList();
        throw new ConflictException("scopeType must be LESSON, MODULE or COURSE");
    }
    private CourseSkill closestSkill(List<CourseSkill> skills, PythonQuizQuestion question) {
        String text = ((question.getQuestionText() == null ? "" : question.getQuestionText()) + " "
                + (question.getExplanation() == null ? "" : question.getExplanation())).toLowerCase(Locale.ROOT);
        return skills.stream().max(Comparator.comparingInt(skill -> {
            int score = 0;
            for (String word : (skill.getName() + " " + clean(skill.getDescription())).toLowerCase(Locale.ROOT).split("\\W+"))
                if (word.length() > 2 && text.contains(word)) score++;
            return score;
        })).orElse(skills.get(0));
    }
    private Quiz courseQuiz(Long courseId, Long quizId) {
        Quiz quiz = quizRepository.findById(quizId).orElseThrow(() -> new NotFoundException("Quiz not found"));
        if (quiz.getCourse() == null || !quiz.getCourse().getId().equals(courseId)
                || quiz.getQuizType() != QuizType.MULTIPLE_CHOICE)
            throw new NotFoundException("Quiz not found in this course");
        return quiz;
    }
    private Course ownedCourse(Long id, User teacher) {
        Course c = courseRepository.findById(id).orElseThrow(() -> new NotFoundException("Course not found"));
        if (!c.getTeacher().getId().equals(teacher.getId())) throw new ForbiddenException("You do not own this course");
        return c;
    }
    private void requireEnrollment(Long courseId, Long studentId) {
        if (!enrollmentRepository.existsByCourse_IdAndLearner_IdAndStatusNot(courseId, studentId, EnrollmentStatus.REMOVED))
            throw new ForbiddenException("You are not enrolled in this course");
    }
    private User requireTeacher() {
        User u = currentUserService.getCurrentUser();
        if (u.getRole() != UserRole.TEACHER) throw new ForbiddenException("Teacher role required");
        return u;
    }
    private User requireStudent() {
        User u = currentUserService.getCurrentUser();
        if (u.getRole() != UserRole.USER) throw new ForbiddenException("Student role required");
        return u;
    }
    private static int orDefault(Integer value, int fallback) { return value == null ? fallback : value; }
    private static String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private static String classify(double score) {
        if (score >= 80) return "MASTERED";
        if (score >= 60) return "PROFICIENT";
        if (score >= 40) return "WEAK";
        return "VERY_WEAK";
    }
}
