package com.aistudyhub.backend.learning;

import com.aistudyhub.backend.dto.request.CourseModuleRequest;
import com.aistudyhub.backend.entity.*;
import com.aistudyhub.backend.enums.*;
import com.aistudyhub.backend.exception.ConflictException;
import com.aistudyhub.backend.exception.ForbiddenException;
import com.aistudyhub.backend.repository.*;
import com.aistudyhub.backend.service.CourseContentService;
import com.aistudyhub.backend.service.CourseSkillExtractionService;
import com.aistudyhub.backend.service.CurrentUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CourseContentServiceTest {

    @Mock CourseRepository courseRepository;
    @Mock CourseEnrollmentRepository enrollmentRepository;
    @Mock CourseModuleRepository moduleRepository;
    @Mock CourseLessonRepository lessonRepository;
    @Mock LessonProgressRepository progressRepository;
    @Mock DocumentRepository documentRepository;
    @Mock CurrentUserService currentUserService;
    @Mock CourseSkillExtractionService skillExtractionService;

    private CourseContentService contentService;
    private User teacher;
    private User learner;
    private Course course;

    @BeforeEach
    void setUp() {
        contentService = new CourseContentService(
                courseRepository,
                enrollmentRepository,
                moduleRepository,
                lessonRepository,
                progressRepository,
                documentRepository,
                currentUserService,
                skillExtractionService
        );
        teacher = user(1L, UserRole.TEACHER, "Teacher");
        learner = user(2L, UserRole.USER, "Student");
        course = Course.builder()
                .id(10L)
                .title("AI Fundamentals")
                .teacher(teacher)
                .status(CourseStatus.PUBLISHED)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    @Test
    void teacherCreatesModuleAtEndOfCourse() {
        when(currentUserService.getCurrentUser()).thenReturn(teacher);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(moduleRepository.countByCourse_Id(10L)).thenReturn(2);
        when(moduleRepository.save(any(CourseModule.class))).thenAnswer(invocation -> {
            CourseModule module = invocation.getArgument(0);
            module.setId(30L);
            module.setCreatedAt(LocalDateTime.now());
            module.setUpdatedAt(LocalDateTime.now());
            return module;
        });

        CourseModuleRequest request = new CourseModuleRequest();
        request.setTitle("Neural Networks");

        var response = contentService.createModule(10L, request);

        assertThat(response.getTitle()).isEqualTo("Neural Networks");
        assertThat(response.getPosition()).isEqualTo(3);
    }

    @Test
    void teacherCannotCreateModuleInAnotherTeachersCourse() {
        User anotherTeacher = user(3L, UserRole.TEACHER, "Another Teacher");
        course.setTeacher(anotherTeacher);
        when(currentUserService.getCurrentUser()).thenReturn(teacher);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));

        CourseModuleRequest request = new CourseModuleRequest();
        request.setTitle("Forbidden module");

        assertThatThrownBy(() -> contentService.createModule(10L, request))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("own");
        verify(moduleRepository, never()).save(any());
    }

    @Test
    void teacherCannotCreateTextLesson() {
        CourseModule module = module(30L);
        when(currentUserService.getCurrentUser()).thenReturn(teacher);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(moduleRepository.findById(30L)).thenReturn(Optional.of(module));
        when(lessonRepository.countByModule_Id(30L)).thenReturn(0);

        var request = new com.aistudyhub.backend.dto.request.CourseLessonRequest();
        request.setTitle("Legacy text lesson");
        request.setContentType(LessonContentType.TEXT);
        request.setContentText("This content must no longer be accepted.");

        assertThatThrownBy(() -> contentService.createLesson(10L, 30L, request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("uploaded AI-processable file");
        verify(lessonRepository, never()).save(any());
    }

    @Test
    void processedDocumentAttachedToNewLessonExtractsOnlyThatLesson() {
        CourseModule module = module(30L);
        Document document = Document.builder()
                .id(90L)
                .title("Processed guide")
                .user(teacher)
                .status(DocumentStatus.ACTIVE)
                .processStatus(DocumentProcessStatus.PROCESSED)
                .cloudFile(CloudFile.builder()
                        .id(91L)
                        .fileType("application/pdf")
                        .build())
                .build();
        when(currentUserService.getCurrentUser()).thenReturn(teacher);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(moduleRepository.findById(30L)).thenReturn(Optional.of(module));
        when(lessonRepository.countByModule_Id(30L)).thenReturn(0);
        when(documentRepository.findById(90L)).thenReturn(Optional.of(document));
        when(lessonRepository.save(any(CourseLesson.class))).thenAnswer(invocation -> {
            CourseLesson lesson = invocation.getArgument(0);
            lesson.setId(40L);
            lesson.setCreatedAt(LocalDateTime.now());
            lesson.setUpdatedAt(LocalDateTime.now());
            return lesson;
        });
        var request = new com.aistudyhub.backend.dto.request.CourseLessonRequest();
        request.setTitle("New lesson using an existing document");
        request.setContentType(LessonContentType.DOCUMENT);
        request.setDocumentId(90L);

        contentService.createLesson(10L, 30L, request);

        verify(skillExtractionService).extractForLesson(40L);
        verify(skillExtractionService, never()).extractForDocument(90L);
    }

    @Test
    void teacherCanRetrySkillExtractionOnlyAfterFailure() {
        CourseModule module = module(30L);
        Document document = Document.builder()
                .id(90L)
                .title("Processed guide")
                .user(teacher)
                .status(DocumentStatus.ACTIVE)
                .processStatus(DocumentProcessStatus.PROCESSED)
                .cloudFile(CloudFile.builder()
                        .id(91L)
                        .fileType("application/pdf")
                        .build())
                .build();
        CourseLesson lesson = CourseLesson.builder()
                .id(40L)
                .module(module)
                .title("Failed extraction")
                .contentType(LessonContentType.DOCUMENT)
                .document(document)
                .status(LessonStatus.DRAFT)
                .position(1)
                .skillExtractionStatus(SkillExtractionStatus.FAILED)
                .skillExtractionError("Gemini unavailable")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
        when(currentUserService.getCurrentUser()).thenReturn(teacher);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(moduleRepository.findById(30L)).thenReturn(Optional.of(module));
        when(lessonRepository.findById(40L)).thenReturn(Optional.of(lesson));
        when(lessonRepository.save(lesson)).thenReturn(lesson);

        var result = contentService.retrySkillExtraction(10L, 30L, 40L);

        assertThat(result.getSkillExtractionStatus())
                .isEqualTo(SkillExtractionStatus.PENDING);
        assertThat(result.getSkillExtractionError()).isNull();
        verify(skillExtractionService).extractForLesson(40L);
    }

    @Test
    void teacherCannotRetryCompletedSkillExtraction() {
        CourseModule module = module(30L);
        CourseLesson lesson = CourseLesson.builder()
                .id(40L)
                .module(module)
                .title("Completed extraction")
                .contentType(LessonContentType.DOCUMENT)
                .status(LessonStatus.DRAFT)
                .position(1)
                .skillExtractionStatus(SkillExtractionStatus.COMPLETED)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
        when(currentUserService.getCurrentUser()).thenReturn(teacher);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(moduleRepository.findById(30L)).thenReturn(Optional.of(module));
        when(lessonRepository.findById(40L)).thenReturn(Optional.of(lesson));

        assertThatThrownBy(() ->
                contentService.retrySkillExtraction(10L, 30L, 40L)
        ).isInstanceOf(ConflictException.class)
                .hasMessageContaining("only be retried after a failure");
        verify(skillExtractionService, never()).extractForLesson(40L);
    }

    @Test
    void studentOnlyReceivesPublishedLessons() {
        CourseModule module = module(30L);
        CourseLesson published = lesson(40L, module, LessonStatus.PUBLISHED);
        when(currentUserService.getCurrentUser()).thenReturn(learner);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(enrollmentRepository.existsByCourse_IdAndLearner_IdAndStatusNot(
                10L,
                2L,
                EnrollmentStatus.REMOVED
        )).thenReturn(true);
        when(moduleRepository.findByCourse_IdOrderByPositionAsc(10L))
                .thenReturn(List.of(module));
        when(lessonRepository
                .findByModule_Course_IdAndStatusOrderByModule_PositionAscPositionAsc(
                        10L,
                        LessonStatus.PUBLISHED
                )).thenReturn(List.of(published));
        when(progressRepository.findByLearner_IdAndLesson_IdIn(2L, List.of(40L)))
                .thenReturn(List.of());
        when(lessonRepository.findByModule_IdAndStatusOrderByPositionAsc(
                30L,
                LessonStatus.PUBLISHED
        )).thenReturn(List.of(published));

        var content = contentService.getCourseContent(10L);

        assertThat(content).hasSize(1);
        assertThat(content.get(0).getLessons())
                .extracting("status")
                .containsExactly(LessonStatus.PUBLISHED);
        verify(lessonRepository, never()).findByModule_IdOrderByPositionAsc(30L);
    }

    @Test
    void unenrolledStudentCannotCompleteLesson() {
        CourseModule module = module(30L);
        CourseLesson lesson = lesson(40L, module, LessonStatus.PUBLISHED);
        when(currentUserService.getCurrentUser()).thenReturn(learner);
        when(lessonRepository.findById(40L)).thenReturn(Optional.of(lesson));
        when(enrollmentRepository.existsByCourse_IdAndLearner_IdAndStatusNot(
                10L,
                2L,
                EnrollmentStatus.REMOVED
        )).thenReturn(false);

        assertThatThrownBy(() -> contentService.markLessonComplete(40L))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("join");
        verify(progressRepository, never()).save(any());
    }

    @Test
    void completingLessonReturnsUpdatedPercentage() {
        CourseModule module = module(30L);
        CourseLesson first = lesson(40L, module, LessonStatus.PUBLISHED);
        CourseLesson second = lesson(41L, module, LessonStatus.PUBLISHED);
        when(currentUserService.getCurrentUser()).thenReturn(learner);
        when(lessonRepository.findById(40L)).thenReturn(Optional.of(first));
        when(enrollmentRepository.existsByCourse_IdAndLearner_IdAndStatusNot(
                10L,
                2L,
                EnrollmentStatus.REMOVED
        )).thenReturn(true);
        when(progressRepository.findByLesson_IdAndLearner_Id(40L, 2L))
                .thenReturn(Optional.empty());
        when(progressRepository.save(any(LessonProgress.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(lessonRepository
                .findByModule_Course_IdAndStatusOrderByModule_PositionAscPositionAsc(
                        10L,
                        LessonStatus.PUBLISHED
                )).thenReturn(List.of(first, second));
        when(progressRepository.findByLearner_IdAndLesson_IdIn(
                2L,
                List.of(40L, 41L)
        )).thenReturn(List.of(
                LessonProgress.builder()
                        .lesson(first)
                        .learner(learner)
                        .completedAt(LocalDateTime.now())
                        .build()
        ));

        var progress = contentService.markLessonComplete(40L);

        assertThat(progress.getCompletedLessons()).isEqualTo(1);
        assertThat(progress.getTotalPublishedLessons()).isEqualTo(2);
        assertThat(progress.getCompletionPercentage()).isEqualTo(50);
    }

    private CourseModule module(Long id) {
        return CourseModule.builder()
                .id(id)
                .course(course)
                .title("Module")
                .position(1)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    private CourseLesson lesson(
            Long id,
            CourseModule module,
            LessonStatus status
    ) {
        return CourseLesson.builder()
                .id(id)
                .module(module)
                .title("Lesson " + id)
                .contentType(LessonContentType.TEXT)
                .contentText("Content")
                .status(status)
                .position(1)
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
