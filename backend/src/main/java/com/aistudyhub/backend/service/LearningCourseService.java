package com.aistudyhub.backend.service;

import com.aistudyhub.backend.dto.request.*;
import com.aistudyhub.backend.dto.response.CourseEnrollmentResponse;
import com.aistudyhub.backend.dto.response.CourseResponse;
import com.aistudyhub.backend.entity.Course;
import com.aistudyhub.backend.entity.CourseEnrollment;
import com.aistudyhub.backend.entity.User;
import com.aistudyhub.backend.enums.CourseStatus;
import com.aistudyhub.backend.enums.EnrollmentStatus;
import com.aistudyhub.backend.enums.UserRole;
import com.aistudyhub.backend.exception.ConflictException;
import com.aistudyhub.backend.exception.ForbiddenException;
import com.aistudyhub.backend.exception.NotFoundException;
import com.aistudyhub.backend.repository.CourseEnrollmentRepository;
import com.aistudyhub.backend.repository.CourseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class LearningCourseService {

    private final CourseRepository courseRepository;
    private final CourseEnrollmentRepository enrollmentRepository;
    private final CurrentUserService currentUserService;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public CourseResponse createCourse(CourseCreateRequest request) {
        User teacher = requireTeacher();
        Course course = Course.builder()
                .title(request.getTitle().trim())
                .description(normalizeNullable(request.getDescription()))
                .teacher(teacher)
                .status(CourseStatus.DRAFT)
                .enrollmentPasswordHash(passwordEncoder.encode(request.getEnrollmentPassword()))
                .build();
        return toCourseResponse(courseRepository.save(course));
    }

    @Transactional(readOnly = true)
    public List<CourseResponse> getTeachingCourses() {
        User teacher = requireTeacher();
        return courseRepository.findByTeacher_IdOrderByCreatedAtDesc(teacher.getId())
                .stream()
                .map(this::toCourseResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CourseResponse> getAvailableCourses() {
        User learner = requireLearner();
        return courseRepository.findAvailableForLearner(learner.getId(), CourseStatus.PUBLISHED)
                .stream()
                .map(this::toCourseResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CourseResponse> getEnrolledCourses() {
        User learner = requireLearner();
        return courseRepository.findEnrolledCourses(learner.getId())
                .stream()
                .map(this::toCourseResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public CourseResponse getCourse(Long courseId) {
        User currentUser = currentUserService.getCurrentUser();
        Course course = findCourse(courseId);
        assertCanView(currentUser, course);
        return toCourseResponse(course);
    }

    @Transactional
    public CourseResponse updateCourse(Long courseId, CourseUpdateRequest request) {
        User teacher = requireTeacher();
        Course course = findOwnedCourse(courseId, teacher);
        course.setTitle(request.getTitle().trim());
        course.setDescription(normalizeNullable(request.getDescription()));
        return toCourseResponse(courseRepository.save(course));
    }

    @Transactional
    public CourseResponse updateStatus(Long courseId, CourseStatusUpdateRequest request) {
        User teacher = requireTeacher();
        Course course = findOwnedCourse(courseId, teacher);
        course.setStatus(request.getStatus());
        return toCourseResponse(courseRepository.save(course));
    }

    @Transactional
    public CourseResponse updateEnrollmentPassword(
            Long courseId,
            CoursePasswordUpdateRequest request
    ) {
        User teacher = requireTeacher();
        Course course = findOwnedCourse(courseId, teacher);
        course.setEnrollmentPasswordHash(
                passwordEncoder.encode(request.getNewEnrollmentPassword())
        );
        return toCourseResponse(courseRepository.save(course));
    }

    @Transactional
    public CourseEnrollmentResponse joinCourse(Long courseId, JoinCourseRequest request) {
        User learner = requireLearner();
        Course course = findCourse(courseId);

        if (course.getStatus() != CourseStatus.PUBLISHED) {
            throw new ConflictException("Course is not open for enrollment");
        }

        CourseEnrollment existing = enrollmentRepository
                .findByCourse_IdAndLearner_Id(courseId, learner.getId())
                .orElse(null);

        if (existing != null && existing.getStatus() != EnrollmentStatus.REMOVED) {
            throw new ConflictException("You have already joined this course");
        }

        if (!passwordEncoder.matches(
                request.getEnrollmentPassword(),
                course.getEnrollmentPasswordHash()
        )) {
            throw new ForbiddenException("Enrollment password is incorrect");
        }

        if (existing != null) {
            existing.setStatus(EnrollmentStatus.ACTIVE);
            existing.setCompletedAt(null);
            return toEnrollmentResponse(enrollmentRepository.save(existing));
        }

        CourseEnrollment enrollment = CourseEnrollment.builder()
                .course(course)
                .learner(learner)
                .status(EnrollmentStatus.ACTIVE)
                .build();
        try {
            return toEnrollmentResponse(enrollmentRepository.saveAndFlush(enrollment));
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("You have already joined this course");
        }
    }

    @Transactional(readOnly = true)
    public List<CourseEnrollmentResponse> getCourseLearners(Long courseId) {
        User teacher = requireTeacher();
        findOwnedCourse(courseId, teacher);
        return enrollmentRepository
                .findByCourse_IdAndStatusNotOrderByEnrolledAtAsc(
                        courseId,
                        EnrollmentStatus.REMOVED
                )
                .stream()
                .map(this::toEnrollmentResponse)
                .toList();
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

    private Course findCourse(Long courseId) {
        return courseRepository.findById(courseId)
                .orElseThrow(() -> new NotFoundException("Course not found"));
    }

    private Course findOwnedCourse(Long courseId, User teacher) {
        Course course = findCourse(courseId);
        if (!course.getTeacher().getId().equals(teacher.getId())) {
            throw new ForbiddenException("You do not own this course");
        }
        return course;
    }

    private void assertCanView(User user, Course course) {
        if (user.getRole() == UserRole.ADMIN) {
            return;
        }
        if (user.getRole() == UserRole.TEACHER
                && course.getTeacher().getId().equals(user.getId())) {
            return;
        }
        if (user.getRole() == UserRole.USER
                && course.getStatus() != CourseStatus.DRAFT
                && enrollmentRepository.existsByCourse_IdAndLearner_IdAndStatusNot(
                        course.getId(),
                        user.getId(),
                        EnrollmentStatus.REMOVED
                )) {
            return;
        }
        throw new ForbiddenException("You cannot access this course");
    }

    private CourseResponse toCourseResponse(Course course) {
        return CourseResponse.builder()
                .id(course.getId())
                .title(course.getTitle())
                .description(course.getDescription())
                .status(course.getStatus())
                .teacherId(course.getTeacher().getId())
                .teacherName(course.getTeacher().getFullName())
                .learnerCount(enrollmentRepository.countByCourse_IdAndStatusNot(
                        course.getId(),
                        EnrollmentStatus.REMOVED
                ))
                .requiresPassword(true)
                .createdAt(course.getCreatedAt())
                .updatedAt(course.getUpdatedAt())
                .build();
    }

    private CourseEnrollmentResponse toEnrollmentResponse(CourseEnrollment enrollment) {
        return CourseEnrollmentResponse.builder()
                .id(enrollment.getId())
                .courseId(enrollment.getCourse().getId())
                .courseTitle(enrollment.getCourse().getTitle())
                .learnerId(enrollment.getLearner().getId())
                .learnerName(enrollment.getLearner().getFullName())
                .learnerEmail(enrollment.getLearner().getEmail())
                .status(enrollment.getStatus())
                .enrolledAt(enrollment.getEnrolledAt())
                .completedAt(enrollment.getCompletedAt())
                .build();
    }

    private String normalizeNullable(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
