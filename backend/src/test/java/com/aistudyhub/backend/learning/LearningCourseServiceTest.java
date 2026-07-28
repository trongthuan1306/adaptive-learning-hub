package com.aistudyhub.backend.learning;

import com.aistudyhub.backend.dto.request.CourseCreateRequest;
import com.aistudyhub.backend.dto.request.CourseStatusUpdateRequest;
import com.aistudyhub.backend.dto.request.JoinCourseRequest;
import com.aistudyhub.backend.dto.response.CourseEnrollmentResponse;
import com.aistudyhub.backend.entity.Course;
import com.aistudyhub.backend.entity.CourseEnrollment;
import com.aistudyhub.backend.entity.User;
import com.aistudyhub.backend.enums.CourseStatus;
import com.aistudyhub.backend.enums.EnrollmentStatus;
import com.aistudyhub.backend.enums.UserRole;
import com.aistudyhub.backend.exception.ConflictException;
import com.aistudyhub.backend.exception.ForbiddenException;
import com.aistudyhub.backend.repository.CourseEnrollmentRepository;
import com.aistudyhub.backend.repository.CourseRepository;
import com.aistudyhub.backend.service.CurrentUserService;
import com.aistudyhub.backend.service.LearningCourseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LearningCourseServiceTest {

    @Mock CourseRepository courseRepository;
    @Mock CourseEnrollmentRepository enrollmentRepository;
    @Mock CurrentUserService currentUserService;
    @Mock PasswordEncoder passwordEncoder;

    private LearningCourseService courseService;
    private User teacher;
    private User learner;

    @BeforeEach
    void setUp() {
        courseService = new LearningCourseService(
                courseRepository,
                enrollmentRepository,
                currentUserService,
                passwordEncoder
        );
        teacher = user(1L, UserRole.TEACHER, "Teacher");
        learner = user(2L, UserRole.USER, "Student");
    }

    @Test
    void teacherCreatesDraftCourseWithHashedEnrollmentPassword() {
        when(currentUserService.getCurrentUser()).thenReturn(teacher);
        when(passwordEncoder.encode("course-secret")).thenReturn("bcrypt-hash");
        when(courseRepository.save(any(Course.class))).thenAnswer(invocation -> {
            Course course = invocation.getArgument(0);
            course.setId(10L);
            course.setCreatedAt(LocalDateTime.now());
            course.setUpdatedAt(LocalDateTime.now());
            return course;
        });
        when(enrollmentRepository.countByCourse_IdAndStatusNot(
                10L,
                EnrollmentStatus.REMOVED
        )).thenReturn(0L);

        var response = courseService.createCourse(createRequest());

        ArgumentCaptor<Course> captor = ArgumentCaptor.forClass(Course.class);
        verify(courseRepository).save(captor.capture());
        Course saved = captor.getValue();
        assertThat(saved.getTeacher()).isEqualTo(teacher);
        assertThat(saved.getStatus()).isEqualTo(CourseStatus.DRAFT);
        assertThat(saved.getEnrollmentPasswordHash()).isEqualTo("bcrypt-hash");
        assertThat(response.isRequiresPassword()).isTrue();
    }

    @Test
    void userCannotCreateCourse() {
        when(currentUserService.getCurrentUser()).thenReturn(learner);

        assertThatThrownBy(() -> courseService.createCourse(createRequest()))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("Teacher");
        verify(courseRepository, never()).save(any());
    }

    @Test
    void learnerJoinsPublishedCourseWithCorrectPassword() {
        Course course = publishedCourse();
        when(currentUserService.getCurrentUser()).thenReturn(learner);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(enrollmentRepository.findByCourse_IdAndLearner_Id(10L, 2L))
                .thenReturn(Optional.empty());
        when(passwordEncoder.matches("course-secret", "bcrypt-hash")).thenReturn(true);
        when(enrollmentRepository.saveAndFlush(any(CourseEnrollment.class)))
                .thenAnswer(invocation -> {
                    CourseEnrollment enrollment = invocation.getArgument(0);
                    enrollment.setId(20L);
                    enrollment.setEnrolledAt(LocalDateTime.now());
                    return enrollment;
                });

        CourseEnrollmentResponse response =
                courseService.joinCourse(10L, joinRequest("course-secret"));

        assertThat(response.getCourseId()).isEqualTo(10L);
        assertThat(response.getLearnerId()).isEqualTo(2L);
        assertThat(response.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
    }

    @Test
    void wrongCoursePasswordDoesNotCreateEnrollment() {
        Course course = publishedCourse();
        when(currentUserService.getCurrentUser()).thenReturn(learner);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(enrollmentRepository.findByCourse_IdAndLearner_Id(10L, 2L))
                .thenReturn(Optional.empty());
        when(passwordEncoder.matches("wrong-password", "bcrypt-hash")).thenReturn(false);

        assertThatThrownBy(() ->
                courseService.joinCourse(10L, joinRequest("wrong-password")))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("incorrect");
        verify(enrollmentRepository, never()).saveAndFlush(any());
    }

    @Test
    void learnerCannotJoinDraftCourse() {
        Course course = publishedCourse();
        course.setStatus(CourseStatus.DRAFT);
        when(currentUserService.getCurrentUser()).thenReturn(learner);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));

        assertThatThrownBy(() ->
                courseService.joinCourse(10L, joinRequest("course-secret")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("not open");
        verify(passwordEncoder, never()).matches(any(), any());
    }

    @Test
    void duplicateEnrollmentIsRejectedBeforePasswordCheck() {
        Course course = publishedCourse();
        CourseEnrollment existing = CourseEnrollment.builder()
                .id(20L)
                .course(course)
                .learner(learner)
                .status(EnrollmentStatus.ACTIVE)
                .build();
        when(currentUserService.getCurrentUser()).thenReturn(learner);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(enrollmentRepository.findByCourse_IdAndLearner_Id(10L, 2L))
                .thenReturn(Optional.of(existing));

        assertThatThrownBy(() ->
                courseService.joinCourse(10L, joinRequest("course-secret")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already joined");
        verify(passwordEncoder, never()).matches(any(), any());
    }

    @Test
    void teacherCannotReadLearnersFromAnotherTeachersCourse() {
        User otherTeacher = user(3L, UserRole.TEACHER, "Other Teacher");
        Course course = publishedCourse();
        course.setTeacher(otherTeacher);
        when(currentUserService.getCurrentUser()).thenReturn(teacher);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));

        assertThatThrownBy(() -> courseService.getCourseLearners(10L))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("do not own");
        verify(enrollmentRepository, never())
                .findByCourse_IdAndStatusNotOrderByEnrolledAtAsc(any(), any());
    }

    @Test
    void teacherCanRepublishArchivedCourse() {
        Course course = publishedCourse();
        course.setStatus(CourseStatus.ARCHIVED);
        when(currentUserService.getCurrentUser()).thenReturn(teacher);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseRepository.save(course)).thenReturn(course);
        when(enrollmentRepository.countByCourse_IdAndStatusNot(
                10L,
                EnrollmentStatus.REMOVED
        )).thenReturn(0L);

        var response = courseService.updateStatus(
                10L,
                statusRequest(CourseStatus.PUBLISHED)
        );

        assertThat(response.getStatus()).isEqualTo(CourseStatus.PUBLISHED);
        verify(courseRepository).save(course);
    }

    @Test
    void teacherCanMoveArchivedCourseBackToDraft() {
        Course course = publishedCourse();
        course.setStatus(CourseStatus.ARCHIVED);
        when(currentUserService.getCurrentUser()).thenReturn(teacher);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseRepository.save(course)).thenReturn(course);
        when(enrollmentRepository.countByCourse_IdAndStatusNot(
                10L,
                EnrollmentStatus.REMOVED
        )).thenReturn(0L);

        var response = courseService.updateStatus(
                10L,
                statusRequest(CourseStatus.DRAFT)
        );

        assertThat(response.getStatus()).isEqualTo(CourseStatus.DRAFT);
    }

    private CourseCreateRequest createRequest() {
        CourseCreateRequest request = new CourseCreateRequest();
        request.setTitle("AI Fundamentals");
        request.setDescription("Course description");
        request.setEnrollmentPassword("course-secret");
        return request;
    }

    private JoinCourseRequest joinRequest(String password) {
        JoinCourseRequest request = new JoinCourseRequest();
        request.setEnrollmentPassword(password);
        return request;
    }

    private CourseStatusUpdateRequest statusRequest(CourseStatus status) {
        CourseStatusUpdateRequest request = new CourseStatusUpdateRequest();
        request.setStatus(status);
        return request;
    }

    private Course publishedCourse() {
        return Course.builder()
                .id(10L)
                .title("AI Fundamentals")
                .teacher(teacher)
                .status(CourseStatus.PUBLISHED)
                .enrollmentPasswordHash("bcrypt-hash")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    private User user(Long id, UserRole role, String name) {
        return User.builder()
                .id(id)
                .role(role)
                .fullName(name)
                .email(name.toLowerCase().replace(" ", "") + "@test.com")
                .build();
    }
}
