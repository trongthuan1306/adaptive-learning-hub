package com.aistudyhub.backend.service;

import com.aistudyhub.backend.entity.CourseLesson;
import com.aistudyhub.backend.enums.SkillExtractionStatus;
import com.aistudyhub.backend.repository.CourseLessonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class SkillExtractionStatusService {
    private static final int MAX_ERROR_LENGTH = 4000;

    private final CourseLessonRepository lessonRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markProcessing(Long lessonId) {
        lessonRepository.findById(lessonId).ifPresent(lesson -> {
            lesson.setSkillExtractionStatus(SkillExtractionStatus.PROCESSING);
            lesson.setSkillExtractionError(null);
            lesson.setSkillExtractionAttemptedAt(LocalDateTime.now());
            lesson.setSkillExtractionCompletedAt(null);
            lessonRepository.save(lesson);
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markCompleted(Long lessonId) {
        lessonRepository.findById(lessonId).ifPresent(lesson -> {
            lesson.setSkillExtractionStatus(SkillExtractionStatus.COMPLETED);
            lesson.setSkillExtractionError(null);
            lesson.setSkillExtractionCompletedAt(LocalDateTime.now());
            lessonRepository.save(lesson);
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(Long lessonId, String error) {
        lessonRepository.findById(lessonId).ifPresent(lesson -> {
            lesson.setSkillExtractionStatus(SkillExtractionStatus.FAILED);
            lesson.setSkillExtractionError(truncate(error));
            lesson.setSkillExtractionCompletedAt(null);
            lessonRepository.save(lesson);
        });
    }

    private String truncate(String value) {
        String message = value == null || value.isBlank()
                ? "Course skill extraction failed"
                : value.trim();
        return message.length() <= MAX_ERROR_LENGTH
                ? message
                : message.substring(0, MAX_ERROR_LENGTH);
    }
}
