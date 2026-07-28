package com.aistudyhub.backend.learning;

import com.aistudyhub.backend.dto.request.CourseSkillRequest;
import com.aistudyhub.backend.dto.request.SkillSuggestionReviewRequest;
import com.aistudyhub.backend.entity.*;
import com.aistudyhub.backend.enums.*;
import com.aistudyhub.backend.repository.*;
import com.aistudyhub.backend.service.CourseSkillService;
import com.aistudyhub.backend.service.CurrentUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CourseSkillServiceTest {
    @Mock CourseRepository courseRepository;
    @Mock CourseSkillRepository skillRepository;
    @Mock CourseSkillCoverageRepository coverageRepository;
    @Mock CourseSkillCoverageChunkRepository coverageChunkRepository;
    @Mock SkillSuggestionRepository suggestionRepository;
    @Mock SkillSuggestionChunkRepository suggestionChunkRepository;
    @Mock CourseLessonRepository lessonRepository;
    @Mock CurrentUserService currentUserService;

    private CourseSkillService service;
    private User teacher;
    private Course course;

    @BeforeEach
    void setUp() {
        service = new CourseSkillService(
                courseRepository,
                skillRepository,
                coverageRepository,
                coverageChunkRepository,
                suggestionRepository,
                suggestionChunkRepository,
                lessonRepository,
                currentUserService
        );
        teacher = User.builder()
                .id(1L).role(UserRole.TEACHER).fullName("Teacher").build();
        course = Course.builder()
                .id(10L).title("AI").teacher(teacher).build();
    }

    @Test
    void teacherCanCreateOfficialSkillManually() {
        when(currentUserService.getCurrentUser()).thenReturn(teacher);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(skillRepository.findByCourse_IdAndNormalizedName(
                10L, "prompt engineering"
        )).thenReturn(Optional.empty());
        when(skillRepository.save(any(CourseSkill.class))).thenAnswer(invocation -> {
            CourseSkill skill = invocation.getArgument(0);
            skill.setId(20L);
            return skill;
        });
        CourseSkillRequest request = new CourseSkillRequest();
        request.setName("  Prompt   Engineering ");
        request.setDescription("Write effective prompts");

        var result = service.createSkill(10L, request);

        assertThat(result.getName()).isEqualTo("Prompt   Engineering");
        assertThat(result.getSource()).isEqualTo(CourseSkillSource.TEACHER);
        assertThat(result.getStatus()).isEqualTo(CourseSkillStatus.ACTIVE);
    }

    @Test
    void acceptingAiSuggestionCreatesOfficialSkill() {
        CourseModule module = CourseModule.builder()
                .id(30L).course(course).title("Module").build();
        Document document = Document.builder().id(40L).title("Guide").build();
        CourseLesson lesson = CourseLesson.builder()
                .id(50L).module(module).title("Lesson").document(document).build();
        SkillSuggestion suggestion = SkillSuggestion.builder()
                .id(60L).course(course).lesson(lesson).document(document)
                .suggestedName("Vector Search")
                .normalizedName("vector search")
                .description("Understand semantic retrieval")
                .confidenceScore(0.92)
                .status(SkillSuggestionStatus.PENDING)
                .build();
        DocumentChunk evidenceChunk = DocumentChunk.builder()
                .id(80L)
                .document(document)
                .chunkIndex(1)
                .chunkText("Semantic retrieval evidence")
                .textLength(27)
                .build();
        when(currentUserService.getCurrentUser()).thenReturn(teacher);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(suggestionRepository.findById(60L))
                .thenReturn(Optional.of(suggestion));
        when(skillRepository.findByCourse_IdAndNormalizedName(
                10L, "vector search"
        )).thenReturn(Optional.empty());
        when(skillRepository.save(any(CourseSkill.class))).thenAnswer(invocation -> {
            CourseSkill skill = invocation.getArgument(0);
            skill.setId(70L);
            return skill;
        });
        when(coverageRepository.save(any(CourseSkillCoverage.class)))
                .thenAnswer(invocation -> {
                    CourseSkillCoverage coverage = invocation.getArgument(0);
                    coverage.setId(90L);
                    return coverage;
                });
        when(suggestionChunkRepository
                .findBySuggestion_IdOrderByChunk_ChunkIndexAsc(60L))
                .thenReturn(java.util.List.of(SkillSuggestionChunk.builder()
                        .id(81L)
                        .suggestion(suggestion)
                        .chunk(evidenceChunk)
                        .build()));
        when(coverageChunkRepository.existsByCoverage_IdAndChunk_Id(90L, 80L))
                .thenReturn(false);
        when(suggestionRepository.save(suggestion)).thenReturn(suggestion);

        var result = service.acceptSuggestion(
                10L, 60L, new SkillSuggestionReviewRequest()
        );

        assertThat(result.getSource()).isEqualTo(CourseSkillSource.AI_APPROVED);
        assertThat(suggestion.getStatus()).isEqualTo(SkillSuggestionStatus.APPROVED);
        assertThat(suggestion.getReviewedBy()).isEqualTo(teacher);
        verify(coverageRepository).save(any(CourseSkillCoverage.class));
        verify(coverageChunkRepository).save(any(CourseSkillCoverageChunk.class));
    }

    @Test
    void acceptingSameSkillFromAnotherLessonAddsCoverageWithoutDuplicatingSkill() {
        CourseModule module = CourseModule.builder()
                .id(30L).course(course).title("Module").build();
        Document document = Document.builder().id(40L).title("Guide").build();
        CourseLesson lesson = CourseLesson.builder()
                .id(51L).module(module).title("Second lesson").document(document).build();
        CourseSkill existingSkill = CourseSkill.builder()
                .id(70L)
                .course(course)
                .name("Vector Search")
                .normalizedName("vector search")
                .status(CourseSkillStatus.ACTIVE)
                .source(CourseSkillSource.AI_APPROVED)
                .createdBy(teacher)
                .build();
        SkillSuggestion suggestion = SkillSuggestion.builder()
                .id(61L).course(course).lesson(lesson).document(document)
                .suggestedName("Vector Search")
                .normalizedName("vector search")
                .matchType(SkillSuggestionMatchType.EXISTING)
                .matchedCourseSkill(existingSkill)
                .confidenceScore(0.9)
                .status(SkillSuggestionStatus.PENDING)
                .build();
        when(currentUserService.getCurrentUser()).thenReturn(teacher);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(suggestionRepository.findById(61L)).thenReturn(Optional.of(suggestion));
        when(suggestionRepository.save(suggestion)).thenReturn(suggestion);

        var result = service.acceptSuggestion(
                10L, 61L, new SkillSuggestionReviewRequest()
        );

        assertThat(result.getId()).isEqualTo(70L);
        verify(skillRepository, never()).save(any(CourseSkill.class));
        verify(coverageRepository).save(any(CourseSkillCoverage.class));
    }

    @Test
    void rejectingSuggestionKeepsAuditHistory() {
        CourseModule module = CourseModule.builder()
                .id(30L).course(course).title("Module").build();
        Document document = Document.builder().id(40L).title("Guide").build();
        CourseLesson lesson = CourseLesson.builder()
                .id(50L).module(module).title("Lesson").document(document).build();
        SkillSuggestion suggestion = SkillSuggestion.builder()
                .id(60L).course(course).lesson(lesson).document(document)
                .suggestedName("Unrelated").normalizedName("unrelated")
                .confidenceScore(0.5).status(SkillSuggestionStatus.PENDING).build();
        when(currentUserService.getCurrentUser()).thenReturn(teacher);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(suggestionRepository.findById(60L))
                .thenReturn(Optional.of(suggestion));
        when(suggestionRepository.save(suggestion)).thenReturn(suggestion);
        SkillSuggestionReviewRequest request = new SkillSuggestionReviewRequest();
        request.setReason("Outside course scope");

        var result = service.rejectSuggestion(10L, 60L, request);

        assertThat(result.getStatus()).isEqualTo(SkillSuggestionStatus.REJECTED);
        assertThat(result.getRejectionReason()).isEqualTo("Outside course scope");
    }
}
