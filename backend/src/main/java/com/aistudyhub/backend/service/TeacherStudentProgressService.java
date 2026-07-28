package com.aistudyhub.backend.service;

import com.aistudyhub.backend.dto.response.StudentCourseProgressResponse;
import com.aistudyhub.backend.dto.response.ClassDashboardSummaryResponse;
import com.aistudyhub.backend.dto.response.StudentCourseProgressResponse.*;
import com.aistudyhub.backend.entity.*;
import com.aistudyhub.backend.enums.*;
import com.aistudyhub.backend.exception.*;
import com.aistudyhub.backend.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TeacherStudentProgressService {
    private final CurrentUserService currentUserService;
    private final CourseRepository courseRepository;
    private final CourseEnrollmentRepository enrollmentRepository;
    private final CourseLessonRepository lessonRepository;
    private final LessonProgressRepository lessonProgressRepository;
    private final QuizAttemptRepository attemptRepository;
    private final StudentSkillMasteryRepository masteryRepository;
    private final StudentCourseClassificationRepository classificationRepository;
    private final StudentClassificationHistoryRepository classificationHistoryRepository;
    private final EssayGradingResultRepository gradingRepository;
    private final LearningPathRepository learningPathRepository;

    @Transactional(readOnly = true)
    public ClassDashboardSummaryResponse getDashboardSummary(Long courseId) {
        requireOwnedCourse(courseId);
        List<QuizAttempt> essayAttempts = attemptRepository
                .findByQuiz_Course_IdOrderBySubmittedAtDesc(courseId)
                .stream()
                .filter(attempt -> Boolean.TRUE.equals(attempt.getValid()))
                .filter(attempt -> attempt.getQuiz().getQuizType() == QuizType.ESSAY)
                .toList();
        Set<String> processingStatuses = Set.of(
                "SUBMITTED", "AI_QUEUED", "AI_GRADING"
        );
        Set<String> reviewStatuses = Set.of("NEEDS_REVIEW", "AI_FAILED");
        long processing = essayAttempts.stream()
                .filter(attempt -> processingStatuses.contains(attempt.getStatus()))
                .count();
        long waitingReview = essayAttempts.stream()
                .filter(attempt -> reviewStatuses.contains(attempt.getStatus()))
                .count();
        long readyToRelease = essayAttempts.stream()
                .filter(attempt -> "GRADED".equals(attempt.getStatus()))
                .count();
        long injectionSubmissions = gradingRepository
                .findByAnswer_Attempt_Quiz_Course_IdAndPromptInjectionDetectedTrue(courseId)
                .stream()
                .map(result -> result.getAnswer().getAttempt().getId())
                .distinct()
                .count();

        List<LearningPath> paths =
                learningPathRepository.findByCourse_IdOrderByCreatedAtDesc(courseId);
        Set<Long> pathsWithNext = paths.stream()
                .map(LearningPath::getPreviousPath)
                .filter(Objects::nonNull)
                .map(LearningPath::getId)
                .collect(Collectors.toSet());
        long completedWithoutNext = paths.stream()
                .filter(path -> path.getStatus() == LearningPathStatus.COMPLETED)
                .filter(path -> !pathsWithNext.contains(path.getId()))
                .count();

        return new ClassDashboardSummaryResponse(
                processing,
                waitingReview,
                readyToRelease,
                injectionSubmissions,
                completedWithoutNext
        );
    }

    @Transactional(readOnly = true)
    public List<StudentCourseProgressResponse> getClassProgress(Long courseId) {
        requireOwnedCourse(courseId);
        return enrollmentRepository
                .findByCourse_IdAndStatusNotOrderByEnrolledAtAsc(
                        courseId, EnrollmentStatus.REMOVED)
                .stream()
                .map(enrollment -> getProgress(
                        courseId, enrollment.getLearner().getId()))
                .toList();
    }

    @Transactional(readOnly = true)
    public StudentCourseProgressResponse getProgress(Long courseId, Long studentId) {
        User teacher = currentUserService.getCurrentUser();
        if (teacher.getRole() != UserRole.TEACHER)
            throw new ForbiddenException("Teacher role required");
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new NotFoundException("Course not found"));
        if (!course.getTeacher().getId().equals(teacher.getId()))
            throw new ForbiddenException("You do not own this course");
        CourseEnrollment enrollment = enrollmentRepository
                .findByCourse_IdAndLearner_Id(courseId, studentId)
                .filter(item -> item.getStatus() != EnrollmentStatus.REMOVED)
                .orElseThrow(() -> new NotFoundException("Student is not enrolled in this course"));

        List<CourseLesson> lessons = lessonRepository
                .findByModule_Course_IdAndStatusOrderByModule_PositionAscPositionAsc(
                        courseId, LessonStatus.PUBLISHED);
        List<Long> lessonIds = lessons.stream().map(CourseLesson::getId).toList();
        Map<Long, LessonProgress> progressMap = lessonIds.isEmpty()
                ? Map.of()
                : lessonProgressRepository.findByLearner_IdAndLesson_IdIn(studentId, lessonIds)
                .stream().collect(Collectors.toMap(
                        progress -> progress.getLesson().getId(), Function.identity()));
        List<LessonItem> lessonItems = lessons.stream().map(lesson -> {
            LessonProgress progress = progressMap.get(lesson.getId());
            return new LessonItem(lesson.getId(), lesson.getModule().getTitle(), lesson.getTitle(),
                    progress != null, progress == null ? null : progress.getCompletedAt());
        }).toList();

        List<QuizAttempt> attempts = attemptRepository
                .findByStudent_IdAndQuiz_Course_IdOrderByStartedAtDesc(studentId, courseId)
                .stream()
                .filter(attempt -> Boolean.TRUE.equals(attempt.getValid()))
                .filter(attempt -> attempt.getPercentage() != null)
                .filter(attempt -> attempt.getQuiz().getQuizType() != QuizType.ESSAY
                        || "RELEASED".equals(attempt.getStatus()))
                .toList();
        List<QuizItem> quizItems = attempts.stream().map(attempt ->
                new QuizItem(attempt.getId(), attempt.getQuiz().getId(), attempt.getQuiz().getTitle(),
                        attempt.getPercentage(), Boolean.TRUE.equals(attempt.getPassed()),
                        attempt.getDurationSeconds(), attempt.getSubmittedAt())).toList();

        List<StudentSkillMastery> masteries = masteryRepository
                .findByStudent_IdAndCourseSkill_Course_IdAndCourseSkill_StatusOrderByMasteryScoreAsc(
                        studentId,
                        courseId,
                        CourseSkillStatus.ACTIVE
                );
        List<SkillItem> skillItems = masteries.stream().map(mastery ->
                new SkillItem(mastery.getCourseSkill().getId(), mastery.getCourseSkill().getName(),
                        mastery.getMasteryScore(), mastery.getAssessmentCount(),
                        mastery.getCorrectCount(), mastery.getIncorrectCount(),
                        level(mastery.getMasteryScore()), mastery.getLastAssessedAt())).toList();

        long completed = progressMap.size();
        int completionPercentage = lessons.isEmpty() ? 0
                : (int) Math.round(completed * 100.0 / lessons.size());
        Double averageQuiz = attempts.isEmpty() ? null
                : attempts.stream().mapToDouble(QuizAttempt::getPercentage).average().orElse(0);
        StudentCourseClassification classification = classificationRepository
                .findByStudent_IdAndCourse_Id(studentId, courseId)
                .orElse(null);
        List<ClassificationHistoryItem> classificationHistory =
                classificationHistoryRepository
                        .findByStudent_IdAndCourse_IdOrderByChangedAtDesc(studentId, courseId)
                        .stream()
                        .map(item -> new ClassificationHistoryItem(
                                item.getId(),
                                item.getPreviousClassification().name(),
                                item.getCurrentClassification().name(),
                                item.getOverallScore(),
                                item.getMasteryAverage(),
                                item.getRecentQuizAverage(),
                                item.getLessonCompletionPercentage(),
                                item.getReason(),
                                item.getChangedAt()
                        ))
                        .toList();

        return new StudentCourseProgressResponse(
                studentId, enrollment.getLearner().getFullName(), enrollment.getLearner().getEmail(),
                enrollment.getEnrolledAt(), lessons.size(), completed, completionPercentage,
                attempts.size(), averageQuiz,
                classification == null ? StudentClassification.UNASSESSED.name()
                        : classification.getClassification().name(),
                classification == null ? null : classification.getOverallScore(),
                classification == null ? null : classification.getMasteryAverage(),
                classification == null ? null : classification.getRecentQuizAverage(),
                classification == null ? null : classification.getLessonCompletionPercentage(),
                classification == null ? masteries.size() : classification.getAssessedSkillCount(),
                classification == null
                        ? masteries.stream().mapToInt(mastery ->
                            mastery.getCorrectCount() + mastery.getIncorrectCount()).sum()
                        : classification.getAnsweredQuestionCount(),
                classification == null
                        ? "The student has not been classified after a quiz submission yet."
                        : classification.getReason(),
                classification == null ? null : classification.getClassifiedAt(),
                lessonItems, quizItems, skillItems, classificationHistory);
    }

    private static String level(double score) {
        if (score >= 80) return "MASTERED";
        if (score >= 60) return "PROFICIENT";
        if (score >= 40) return "WEAK";
        return "VERY_WEAK";
    }

    private Course requireOwnedCourse(Long courseId) {
        User teacher = currentUserService.getCurrentUser();
        if (teacher.getRole() != UserRole.TEACHER)
            throw new ForbiddenException("Teacher role required");
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new NotFoundException("Course not found"));
        if (!course.getTeacher().getId().equals(teacher.getId()))
            throw new ForbiddenException("You do not own this course");
        return course;
    }
}
