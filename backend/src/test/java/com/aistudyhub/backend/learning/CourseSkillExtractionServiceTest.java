package com.aistudyhub.backend.learning;

import com.aistudyhub.backend.entity.*;
import com.aistudyhub.backend.enums.*;
import com.aistudyhub.backend.repository.*;
import com.aistudyhub.backend.service.CourseSkillExtractionService;
import com.aistudyhub.backend.service.SkillExtractionStatusService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CourseSkillExtractionServiceTest {
    @Mock CourseLessonRepository lessonRepository;
    @Mock DocumentChunkRepository chunkRepository;
    @Mock CourseSkillRepository skillRepository;
    @Mock CourseSkillCoverageRepository coverageRepository;
    @Mock CourseSkillCoverageChunkRepository coverageChunkRepository;
    @Mock SkillSuggestionRepository suggestionRepository;
    @Mock SkillSuggestionChunkRepository suggestionChunkRepository;
    @Mock SkillExtractionStatusService statusService;

    private CourseSkillExtractionService service;
    private Course course;
    private CourseModule module;
    private Document document;
    private CourseLesson sourceLesson;
    private CourseLesson targetLesson;

    @BeforeEach
    void setUp() {
        service = new CourseSkillExtractionService(
                lessonRepository,
                chunkRepository,
                skillRepository,
                coverageRepository,
                coverageChunkRepository,
                suggestionRepository,
                suggestionChunkRepository,
                statusService
        );
        course = Course.builder().id(10L).title("English").build();
        module = CourseModule.builder()
                .id(20L).course(course).title("Grammar").position(1).build();
        document = Document.builder()
                .id(30L)
                .title("IELTS guide")
                .processStatus(DocumentProcessStatus.PROCESSED)
                .build();
        sourceLesson = CourseLesson.builder()
                .id(40L).module(module).title("Original").document(document).build();
        targetLesson = CourseLesson.builder()
                .id(41L).module(module).title("Reused").document(document).build();
    }

    @Test
    void approvedDocumentSkillIsLinkedWithoutCallingGemini() {
        CourseSkill skill = CourseSkill.builder()
                .id(50L)
                .course(course)
                .name("Using Tenses")
                .normalizedName("using tenses")
                .status(CourseSkillStatus.ACTIVE)
                .source(CourseSkillSource.AI_APPROVED)
                .build();
        CourseSkillCoverage sourceCoverage = CourseSkillCoverage.builder()
                .id(60L)
                .courseSkill(skill)
                .lesson(sourceLesson)
                .document(document)
                .build();
        DocumentChunk evidenceChunk = DocumentChunk.builder()
                .id(80L)
                .document(document)
                .chunkIndex(2)
                .chunkText("Evidence for using tenses")
                .textLength(25)
                .build();
        stubTargetWithoutExtraction();
        when(coverageRepository
                .findByCourseSkill_Course_IdAndDocument_IdOrderByCreatedAtAsc(
                        10L, 30L
                )).thenReturn(List.of(sourceCoverage));
        when(suggestionRepository
                .findByCourse_IdAndDocument_IdOrderByCreatedAtAsc(10L, 30L))
                .thenReturn(List.of());
        when(coverageRepository.findByCourseSkill_IdAndLesson_Id(50L, 41L))
                .thenReturn(Optional.empty());
        when(coverageRepository.save(any(CourseSkillCoverage.class)))
                .thenAnswer(invocation -> {
                    CourseSkillCoverage coverage = invocation.getArgument(0);
                    coverage.setId(61L);
                    return coverage;
                });
        when(coverageChunkRepository
                .findByCoverage_IdOrderByChunk_ChunkIndexAsc(60L))
                .thenReturn(List.of(CourseSkillCoverageChunk.builder()
                        .id(81L)
                        .coverage(sourceCoverage)
                        .chunk(evidenceChunk)
                        .build()));
        when(coverageChunkRepository.existsByCoverage_IdAndChunk_Id(61L, 80L))
                .thenReturn(false);

        service.extractForLesson(41L);

        ArgumentCaptor<CourseSkillCoverage> captor =
                ArgumentCaptor.forClass(CourseSkillCoverage.class);
        verify(coverageRepository).save(captor.capture());
        assertThat(captor.getValue().getCourseSkill()).isEqualTo(skill);
        assertThat(captor.getValue().getLesson()).isEqualTo(targetLesson);
        assertThat(captor.getValue().getDocument()).isEqualTo(document);
        ArgumentCaptor<CourseSkillCoverageChunk> evidenceCaptor =
                ArgumentCaptor.forClass(CourseSkillCoverageChunk.class);
        verify(coverageChunkRepository).save(evidenceCaptor.capture());
        assertThat(evidenceCaptor.getValue().getCoverage().getId()).isEqualTo(61L);
        assertThat(evidenceCaptor.getValue().getChunk()).isEqualTo(evidenceChunk);
        verifyNoInteractions(chunkRepository);
        verify(statusService).markProcessing(41L);
        verify(statusService).markCompleted(41L);
    }

    @Test
    void pendingDocumentSuggestionIsCopiedWithoutCallingGemini() {
        SkillSuggestion sourceSuggestion = SkillSuggestion.builder()
                .id(70L)
                .course(course)
                .lesson(sourceLesson)
                .document(document)
                .suggestedName("Academic paraphrasing")
                .normalizedName("academic paraphrasing")
                .description("Paraphrase academic sentences")
                .confidenceScore(0.9)
                .matchType(SkillSuggestionMatchType.NEW)
                .status(SkillSuggestionStatus.PENDING)
                .build();
        stubTargetWithoutExtraction();
        when(coverageRepository
                .findByCourseSkill_Course_IdAndDocument_IdOrderByCreatedAtAsc(
                        10L, 30L
                )).thenReturn(List.of());
        when(suggestionRepository
                .findByCourse_IdAndDocument_IdOrderByCreatedAtAsc(10L, 30L))
                .thenReturn(List.of(sourceSuggestion));
        when(suggestionRepository
                .findByCourse_IdAndLesson_IdAndNormalizedName(
                        10L, 41L, "academic paraphrasing"
                )).thenReturn(Optional.empty());
        when(skillRepository.findByCourse_IdAndNormalizedName(
                10L, "academic paraphrasing"
        )).thenReturn(Optional.empty());

        service.extractForLesson(41L);

        ArgumentCaptor<SkillSuggestion> captor =
                ArgumentCaptor.forClass(SkillSuggestion.class);
        verify(suggestionRepository).save(captor.capture());
        assertThat(captor.getValue().getLesson()).isEqualTo(targetLesson);
        assertThat(captor.getValue().getStatus())
                .isEqualTo(SkillSuggestionStatus.PENDING);
        assertThat(captor.getValue().getSuggestedName())
                .isEqualTo("Academic paraphrasing");
        verifyNoInteractions(chunkRepository);
        verify(statusService).markCompleted(41L);
    }

    @Test
    void documentWithoutCourseSkillMetadataFallsThroughToChunkExtraction() {
        stubTargetWithoutExtraction();
        when(coverageRepository
                .findByCourseSkill_Course_IdAndDocument_IdOrderByCreatedAtAsc(
                        10L, 30L
                )).thenReturn(List.of());
        when(suggestionRepository
                .findByCourse_IdAndDocument_IdOrderByCreatedAtAsc(10L, 30L))
                .thenReturn(List.of());
        when(chunkRepository.findByDocumentIdOrderByChunkIndexAsc(30L))
                .thenReturn(List.of());

        service.extractForLesson(41L);

        verify(chunkRepository).findByDocumentIdOrderByChunkIndexAsc(30L);
        verify(coverageRepository, never()).save(any());
        verify(suggestionRepository, never()).save(any());
        verify(statusService).markFailed(
                41L,
                "Processed document has no extracted chunks"
        );
    }

    private void stubTargetWithoutExtraction() {
        when(lessonRepository.findById(41L)).thenReturn(Optional.of(targetLesson));
        when(suggestionRepository.existsByLesson_IdAndDocument_Id(41L, 30L))
                .thenReturn(false);
        when(coverageRepository.existsByLesson_IdAndDocument_Id(41L, 30L))
                .thenReturn(false);
    }
}
