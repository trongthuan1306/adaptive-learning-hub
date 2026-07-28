package com.aistudyhub.backend.service;

import com.aistudyhub.backend.dto.request.CourseLearningStrategyRequest;
import com.aistudyhub.backend.dto.response.CourseClassificationOverviewResponse;
import com.aistudyhub.backend.dto.response.CourseClassificationOverviewResponse.*;
import com.aistudyhub.backend.dto.response.CourseLearningStrategyResponse;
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
public class CourseLearningStrategyService {

    private static final List<StudentClassification> STRATEGY_GROUPS = List.of(
            StudentClassification.NEEDS_SUPPORT,
            StudentClassification.AVERAGE,
            StudentClassification.ADVANCED
    );

    private static final List<StudentClassification> OVERVIEW_GROUPS = List.of(
            StudentClassification.NEEDS_SUPPORT,
            StudentClassification.AVERAGE,
            StudentClassification.ADVANCED,
            StudentClassification.UNASSESSED
    );

    private final CourseRepository courseRepository;
    private final CourseEnrollmentRepository enrollmentRepository;
    private final CourseLearningStrategyRepository strategyRepository;
    private final StudentCourseClassificationRepository classificationRepository;
    private final CurrentUserService currentUserService;

    @Transactional
    public List<CourseLearningStrategyResponse> getStrategies(Long courseId) {
        Course course = ownedCourse(courseId);
        return ensureDefaults(course).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public CourseLearningStrategyResponse updateStrategy(
            Long courseId,
            StudentClassification classification,
            CourseLearningStrategyRequest request
    ) {
        requireStrategyGroup(classification);
        Course course = ownedCourse(courseId);
        ensureDefaults(course);
        if (request.getReviewRatio() + request.getChallengeRatio() > 100) {
            throw new ConflictException(
                    "Review ratio and challenge ratio cannot exceed 100% in total"
            );
        }
        CourseLearningStrategy strategy = strategyRepository
                .findByCourse_IdAndClassification(courseId, classification)
                .orElseThrow(() -> new NotFoundException("Learning strategy not found"));
        strategy.setDisplayName(request.getDisplayName().trim());
        strategy.setObjective(request.getObjective().trim());
        strategy.setTeachingGuidance(request.getTeachingGuidance().trim());
        strategy.setTargetSkillCount(request.getTargetSkillCount());
        strategy.setActivityCount(request.getActivityCount());
        strategy.setDifficulty(request.getDifficulty());
        strategy.setReviewRatio(request.getReviewRatio());
        strategy.setChallengeRatio(request.getChallengeRatio());
        strategy.setMasteryTarget(request.getMasteryTarget());
        strategy.setFinalQuizEnabled(request.getFinalQuizEnabled());
        strategy.setFinalQuizQuestionCount(request.getFinalQuizQuestionCount());
        strategy.setFinalEssayEnabled(request.getFinalEssayEnabled());
        strategy.setFinalEssayQuestionCount(request.getFinalEssayQuestionCount());
        strategy.setActive(request.getActive());
        return toResponse(strategyRepository.save(strategy));
    }

    @Transactional
    public CourseClassificationOverviewResponse getClassificationOverview(Long courseId) {
        Course course = ownedCourse(courseId);
        List<CourseLearningStrategy> strategies = ensureDefaults(course);
        Map<StudentClassification, String> displayNames = strategies.stream()
                .collect(Collectors.toMap(
                        CourseLearningStrategy::getClassification,
                        CourseLearningStrategy::getDisplayName
                ));
        displayNames.put(StudentClassification.UNASSESSED, "Chưa đủ dữ liệu");

        Map<Long, StudentCourseClassification> classifications =
                classificationRepository.findByCourse_Id(courseId).stream()
                        .collect(Collectors.toMap(
                                item -> item.getStudent().getId(),
                                Function.identity(),
                                (first, ignored) -> first
                        ));
        EnumMap<StudentClassification, List<ClassificationMember>> members =
                new EnumMap<>(StudentClassification.class);
        OVERVIEW_GROUPS.forEach(group -> members.put(group, new ArrayList<>()));

        List<CourseEnrollment> enrollments = enrollmentRepository
                .findByCourse_IdAndStatusNotOrderByEnrolledAtAsc(
                        courseId,
                        EnrollmentStatus.REMOVED
                );
        for (CourseEnrollment enrollment : enrollments) {
            User student = enrollment.getLearner();
            StudentCourseClassification item = classifications.get(student.getId());
            StudentClassification group = item == null
                    ? StudentClassification.UNASSESSED
                    : item.getClassification();
            members.get(group).add(new ClassificationMember(
                    student.getId(),
                    student.getFullName(),
                    student.getEmail(),
                    item == null ? null : item.getOverallScore(),
                    item == null ? null : item.getMasteryAverage(),
                    item == null ? null : item.getRecentQuizAverage(),
                    item == null ? null : item.getLessonCompletionPercentage(),
                    item == null ? 0 : item.getCompletedQuizCount(),
                    item == null ? 0 : item.getAssessedSkillCount(),
                    item == null ? 0 : item.getAnsweredQuestionCount(),
                    item == null ? "Student has not submitted enough assessment data."
                            : item.getReason(),
                    item == null ? null : item.getClassifiedAt()
            ));
        }

        List<ClassificationGroup> groups = OVERVIEW_GROUPS.stream()
                .map(group -> new ClassificationGroup(
                        group,
                        displayNames.get(group),
                        members.get(group).size(),
                        List.copyOf(members.get(group))
                ))
                .toList();
        return new CourseClassificationOverviewResponse(
                courseId,
                enrollments.size(),
                groups
        );
    }

    private List<CourseLearningStrategy> ensureDefaults(Course course) {
        Map<StudentClassification, CourseLearningStrategy> existing =
                strategyRepository.findByCourse_Id(course.getId()).stream()
                        .collect(Collectors.toMap(
                                CourseLearningStrategy::getClassification,
                                Function.identity()
                        ));
        List<CourseLearningStrategy> missing = STRATEGY_GROUPS.stream()
                .filter(group -> !existing.containsKey(group))
                .map(group -> defaultStrategy(course, group))
                .toList();
        if (!missing.isEmpty()) {
            strategyRepository.saveAll(missing).forEach(
                    strategy -> existing.put(strategy.getClassification(), strategy)
            );
        }
        return STRATEGY_GROUPS.stream().map(existing::get).toList();
    }

    private CourseLearningStrategy defaultStrategy(
            Course course,
            StudentClassification classification
    ) {
        return switch (classification) {
            case NEEDS_SUPPORT -> CourseLearningStrategy.builder()
                    .course(course)
                    .classification(classification)
                    .displayName("Nhóm cần hỗ trợ")
                    .objective("Củng cố kiến thức nền, tạo cảm giác tiến bộ và giảm nguy cơ bỏ cuộc.")
                    .teachingGuidance(
                            "Chia nhỏ nội dung, giải thích từng bước, ưu tiên skill yếu nhất "
                                    + "và sử dụng bài tập tăng dần độ khó."
                    )
                    .targetSkillCount(2)
                    .activityCount(3)
                    .difficulty(QuizDifficulty.EASY)
                    .reviewRatio(60)
                    .challengeRatio(10)
                    .masteryTarget(65)
                    .finalQuizEnabled(true)
                    .finalQuizQuestionCount(5)
                    .finalEssayEnabled(false)
                    .finalEssayQuestionCount(0)
                    .active(true)
                    .build();
            case AVERAGE -> CourseLearningStrategy.builder()
                    .course(course)
                    .classification(classification)
                    .displayName("Nhóm trung bình")
                    .objective("Củng cố sự ổn định và tạo điểm bứt phá lên nhóm xuất sắc.")
                    .teachingGuidance(
                            "Kết hợp ôn tập có chọn lọc với bài vận dụng, tập trung skill "
                                    + "chưa vững và tăng dần tỷ lệ thử thách."
                    )
                    .targetSkillCount(3)
                    .activityCount(4)
                    .difficulty(QuizDifficulty.MEDIUM)
                    .reviewRatio(35)
                    .challengeRatio(35)
                    .masteryTarget(80)
                    .finalQuizEnabled(true)
                    .finalQuizQuestionCount(8)
                    .finalEssayEnabled(false)
                    .finalEssayQuestionCount(0)
                    .active(true)
                    .build();
            case ADVANCED -> CourseLearningStrategy.builder()
                    .course(course)
                    .classification(classification)
                    .displayName("Nhóm xuất sắc")
                    .objective("Duy trì hứng thú bằng nội dung nâng cao và thử thách có chiều sâu.")
                    .teachingGuidance(
                            "Giảm nội dung lặp lại, ưu tiên skill nâng cao, bài toán mở, "
                                    + "vận dụng tổng hợp và yêu cầu giải thích lập luận."
                    )
                    .targetSkillCount(4)
                    .activityCount(5)
                    .difficulty(QuizDifficulty.HARD)
                    .reviewRatio(15)
                    .challengeRatio(70)
                    .masteryTarget(90)
                    .finalQuizEnabled(true)
                    .finalQuizQuestionCount(10)
                    .finalEssayEnabled(false)
                    .finalEssayQuestionCount(0)
                    .active(true)
                    .build();
            case UNASSESSED -> throw new IllegalArgumentException(
                    "UNASSESSED does not have a learning strategy"
            );
        };
    }

    private Course ownedCourse(Long courseId) {
        User teacher = currentUserService.getCurrentUser();
        if (teacher.getRole() != UserRole.TEACHER) {
            throw new ForbiddenException("Teacher role is required");
        }
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new NotFoundException("Course not found"));
        if (!course.getTeacher().getId().equals(teacher.getId())) {
            throw new ForbiddenException("You do not own this course");
        }
        return course;
    }

    private void requireStrategyGroup(StudentClassification classification) {
        if (!STRATEGY_GROUPS.contains(classification)) {
            throw new ConflictException(
                    "Only NEEDS_SUPPORT, AVERAGE and ADVANCED can have strategies"
            );
        }
    }

    private CourseLearningStrategyResponse toResponse(CourseLearningStrategy strategy) {
        return CourseLearningStrategyResponse.builder()
                .id(strategy.getId())
                .courseId(strategy.getCourse().getId())
                .classification(strategy.getClassification())
                .displayName(strategy.getDisplayName())
                .objective(strategy.getObjective())
                .teachingGuidance(strategy.getTeachingGuidance())
                .targetSkillCount(strategy.getTargetSkillCount())
                .activityCount(strategy.getActivityCount())
                .difficulty(strategy.getDifficulty())
                .reviewRatio(strategy.getReviewRatio())
                .challengeRatio(strategy.getChallengeRatio())
                .masteryTarget(strategy.getMasteryTarget())
                .finalQuizEnabled(strategy.getFinalQuizEnabled())
                .finalQuizQuestionCount(strategy.getFinalQuizQuestionCount())
                .finalEssayEnabled(strategy.getFinalEssayEnabled())
                .finalEssayQuestionCount(strategy.getFinalEssayQuestionCount())
                .active(strategy.getActive())
                .createdAt(strategy.getCreatedAt())
                .updatedAt(strategy.getUpdatedAt())
                .build();
    }
}
