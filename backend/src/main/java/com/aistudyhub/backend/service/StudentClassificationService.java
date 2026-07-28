package com.aistudyhub.backend.service;

import com.aistudyhub.backend.entity.*;
import com.aistudyhub.backend.enums.CourseSkillStatus;
import com.aistudyhub.backend.enums.LessonStatus;
import com.aistudyhub.backend.enums.QuizType;
import com.aistudyhub.backend.enums.StudentClassification;
import com.aistudyhub.backend.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class StudentClassificationService {

    static final int MIN_COMPLETED_QUIZZES = 1;
    static final int MIN_ASSESSED_SKILLS = 2;
    static final int MIN_ANSWERED_QUESTIONS = 5;
    static final int RECENT_QUIZ_LIMIT = 5;

    private final QuizAttemptRepository attemptRepository;
    private final StudentSkillMasteryRepository masteryRepository;
    private final CourseLessonRepository lessonRepository;
    private final LessonProgressRepository lessonProgressRepository;
    private final StudentCourseClassificationRepository classificationRepository;
    private final StudentClassificationHistoryRepository historyRepository;

    @Transactional
    public StudentCourseClassification recalculate(
            User student,
            Course course,
            LocalDateTime calculatedAt
    ) {
        Long studentId = student.getId();
        Long courseId = course.getId();

        List<QuizAttempt> completedAttempts = attemptRepository
                .findByStudent_IdAndQuiz_Course_IdOrderByStartedAtDesc(studentId, courseId)
                .stream()
                .filter(attempt -> Boolean.TRUE.equals(attempt.getValid()))
                .filter(attempt -> attempt.getPercentage() != null)
                .filter(attempt -> attempt.getQuiz().getQuizType() != QuizType.ESSAY
                        || "RELEASED".equals(attempt.getStatus()))
                .toList();
        List<StudentSkillMastery> masteries = masteryRepository
                .findByStudent_IdAndCourseSkill_Course_IdAndCourseSkill_StatusOrderByMasteryScoreAsc(
                        studentId,
                        courseId,
                        CourseSkillStatus.ACTIVE
                );
        List<CourseLesson> publishedLessons = lessonRepository
                .findByModule_Course_IdAndStatusOrderByModule_PositionAscPositionAsc(
                        courseId,
                        LessonStatus.PUBLISHED
                );

        double masteryAverage = masteries.stream()
                .mapToDouble(StudentSkillMastery::getMasteryScore)
                .average()
                .orElse(0);
        double recentQuizAverage = completedAttempts.stream()
                .limit(RECENT_QUIZ_LIMIT)
                .mapToDouble(QuizAttempt::getPercentage)
                .average()
                .orElse(0);
        int answeredQuestionCount = masteries.stream()
                .mapToInt(mastery -> mastery.getCorrectCount() + mastery.getIncorrectCount())
                .sum();
        int completedLessonCount = publishedLessons.isEmpty()
                ? 0
                : lessonProgressRepository.findByLearner_IdAndLesson_IdIn(
                        studentId,
                        publishedLessons.stream().map(CourseLesson::getId).toList()
                ).size();
        double lessonCompletion = publishedLessons.isEmpty()
                ? 0
                : completedLessonCount * 100.0 / publishedLessons.size();
        double overallScore = masteryAverage * 0.70
                + recentQuizAverage * 0.20
                + lessonCompletion * 0.10;

        StudentCourseClassification current = classificationRepository
                .findByStudent_IdAndCourse_Id(studentId, courseId)
                .orElse(null);
        StudentClassification previous = current == null
                ? StudentClassification.UNASSESSED
                : current.getClassification();
        boolean enoughEvidence = completedAttempts.size() >= MIN_COMPLETED_QUIZZES
                && masteries.size() >= MIN_ASSESSED_SKILLS
                && answeredQuestionCount >= MIN_ANSWERED_QUESTIONS;
        StudentClassification next = enoughEvidence
                ? classifyWithHysteresis(overallScore, previous)
                : StudentClassification.UNASSESSED;
        String reason = reason(
                next,
                enoughEvidence,
                overallScore,
                masteryAverage,
                recentQuizAverage,
                lessonCompletion,
                completedAttempts.size(),
                masteries.size(),
                answeredQuestionCount
        );

        StudentCourseClassification classification = current == null
                ? StudentCourseClassification.builder()
                    .student(student)
                    .course(course)
                    .createdAt(calculatedAt)
                    .build()
                : current;
        classification.setClassification(next);
        classification.setOverallScore(round(overallScore));
        classification.setMasteryAverage(round(masteryAverage));
        classification.setRecentQuizAverage(round(recentQuizAverage));
        classification.setLessonCompletionPercentage(round(lessonCompletion));
        classification.setCompletedQuizCount(completedAttempts.size());
        classification.setAssessedSkillCount(masteries.size());
        classification.setAnsweredQuestionCount(answeredQuestionCount);
        classification.setReason(reason);
        classification.setClassifiedAt(calculatedAt);
        classification.setUpdatedAt(calculatedAt);
        classification = classificationRepository.save(classification);

        boolean firstRealClassification = current == null
                && next != StudentClassification.UNASSESSED;
        if (firstRealClassification || current != null && previous != next) {
            historyRepository.save(StudentClassificationHistory.builder()
                    .student(student)
                    .course(course)
                    .previousClassification(previous)
                    .currentClassification(next)
                    .overallScore(round(overallScore))
                    .masteryAverage(round(masteryAverage))
                    .recentQuizAverage(round(recentQuizAverage))
                    .lessonCompletionPercentage(round(lessonCompletion))
                    .reason(reason)
                    .changedAt(calculatedAt)
                    .build());
        }
        return classification;
    }

    static StudentClassification classifyWithHysteresis(
            double score,
            StudentClassification previous
    ) {
        if (previous == StudentClassification.NEEDS_SUPPORT) {
            if (score >= 80) return StudentClassification.ADVANCED;
            return score >= 55
                    ? StudentClassification.AVERAGE
                    : StudentClassification.NEEDS_SUPPORT;
        }
        if (previous == StudentClassification.AVERAGE) {
            if (score >= 80) return StudentClassification.ADVANCED;
            return score < 45
                    ? StudentClassification.NEEDS_SUPPORT
                    : StudentClassification.AVERAGE;
        }
        if (previous == StudentClassification.ADVANCED) {
            if (score < 45) return StudentClassification.NEEDS_SUPPORT;
            return score < 75
                    ? StudentClassification.AVERAGE
                    : StudentClassification.ADVANCED;
        }
        if (score >= 80) return StudentClassification.ADVANCED;
        if (score >= 50) return StudentClassification.AVERAGE;
        return StudentClassification.NEEDS_SUPPORT;
    }

    private static String reason(
            StudentClassification classification,
            boolean enoughEvidence,
            double overall,
            double mastery,
            double quizzes,
            double lessons,
            int quizCount,
            int skillCount,
            int answerCount
    ) {
        if (!enoughEvidence) {
            return String.format(
                    Locale.US,
                    "Insufficient evidence: %d/%d completed quizzes, %d/%d assessed skills, %d/%d answered questions.",
                    quizCount,
                    MIN_COMPLETED_QUIZZES,
                    skillCount,
                    MIN_ASSESSED_SKILLS,
                    answerCount,
                    MIN_ANSWERED_QUESTIONS
            );
        }
        return String.format(
                Locale.US,
                "%s from overall %.2f = mastery %.2f x 70%% + recent quiz %.2f x 20%% + lesson completion %.2f x 10%%.",
                classification,
                overall,
                mastery,
                quizzes,
                lessons
        );
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
