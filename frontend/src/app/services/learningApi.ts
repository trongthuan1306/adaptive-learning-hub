import { apiClient } from "./apiClient";

export type CourseStatus = "DRAFT" | "PUBLISHED" | "ARCHIVED";
export type EnrollmentStatus = "ACTIVE" | "COMPLETED" | "REMOVED";
export type LessonStatus = "DRAFT" | "PUBLISHED";
export type LessonContentType = "TEXT" | "DOCUMENT" | "VIDEO" | "VIDEO_LINK";
export type SkillExtractionStatus =
  | "NOT_STARTED"
  | "PENDING"
  | "PROCESSING"
  | "COMPLETED"
  | "FAILED";

export type Course = {
  id: number;
  title: string;
  description?: string | null;
  status: CourseStatus;
  teacherId: number;
  teacherName: string;
  learnerCount: number;
  requiresPassword: boolean;
  createdAt: string;
  updatedAt: string;
};

export type CourseEnrollment = {
  id: number;
  courseId: number;
  courseTitle: string;
  learnerId: number;
  learnerName: string;
  learnerEmail: string;
  status: EnrollmentStatus;
  enrolledAt: string;
  completedAt?: string | null;
};

export type CourseLesson = {
  id: number;
  moduleId: number;
  title: string;
  description?: string | null;
  contentType: LessonContentType;
  contentText?: string | null;
  resourceUrl?: string | null;
  documentId?: number | null;
  documentTitle?: string | null;
  documentFileType?: string | null;
  documentProcessStatus?:
    | "UPLOADED"
    | "STORED_ONLY"
    | "PROCESSING"
    | "PROCESSED"
    | "FAILED"
    | null;
  status: LessonStatus;
  position: number;
  skillExtractionStatus: SkillExtractionStatus;
  skillExtractionError?: string | null;
  skillExtractionAttemptedAt?: string | null;
  skillExtractionCompletedAt?: string | null;
  completed: boolean;
  completedAt?: string | null;
  createdAt: string;
  updatedAt: string;
};

export type CourseModule = {
  id: number;
  courseId: number;
  title: string;
  description?: string | null;
  position: number;
  lessons: CourseLesson[];
  createdAt: string;
  updatedAt: string;
};

export type CourseProgress = {
  courseId: number;
  totalPublishedLessons: number;
  completedLessons: number;
  completionPercentage: number;
};

export type StudentClassification =
  | "UNASSESSED"
  | "NEEDS_SUPPORT"
  | "AVERAGE"
  | "ADVANCED";

export type CourseLearningStrategy = {
  id: number;
  courseId: number;
  classification: Exclude<StudentClassification, "UNASSESSED">;
  displayName: string;
  objective: string;
  teachingGuidance: string;
  targetSkillCount: number;
  activityCount: number;
  difficulty: "EASY" | "MEDIUM" | "HARD";
  reviewRatio: number;
  challengeRatio: number;
  masteryTarget: number;
  finalQuizEnabled: boolean;
  finalQuizQuestionCount: number;
  finalEssayEnabled: boolean;
  finalEssayQuestionCount: number;
  active: boolean;
  createdAt: string;
  updatedAt: string;
};

export type CourseClassificationOverview = {
  courseId: number;
  totalStudents: number;
  groups: Array<{
    classification: StudentClassification;
    displayName: string;
    memberCount: number;
    members: Array<{
      studentId: number;
      studentName: string;
      studentEmail: string;
      overallScore?: number | null;
      masteryAverage?: number | null;
      recentQuizAverage?: number | null;
      lessonCompletionPercentage?: number | null;
      completedQuizCount: number;
      assessedSkillCount: number;
      answeredQuestionCount: number;
      reason: string;
      classifiedAt?: string | null;
    }>;
  }>;
};

export type LearningPathStatus =
  | "DRAFT"
  | "PUBLISHED"
  | "IN_PROGRESS"
  | "COMPLETED"
  | "EXPIRED";

export type LearningPathActivity = {
  id: number;
  position: number;
  type: "REVIEW" | "STANDARD" | "CHALLENGE";
  title: string;
  objective: string;
  instructions: string;
  completionCriteria: string;
  completed: boolean;
  completedAt?: string | null;
  skillIds: number[];
  skillNames: string[];
  sources: Array<{
    chunkId: number;
    documentId: number;
    documentTitle: string;
    chunkIndex: number;
  }>;
};

export type LearningPath = {
  id: number;
  courseId: number;
  studentId: number;
  studentName: string;
  classification: Exclude<StudentClassification, "UNASSESSED">;
  scopeType: "MODULE" | "COURSE";
  scopeId?: number | null;
  scopeTitle: string;
  status: LearningPathStatus;
  title: string;
  rationale: string;
  targetMastery: number;
  reviewRatio: number;
  standardRatio: number;
  challengeRatio: number;
  difficulty: "EASY" | "MEDIUM" | "HARD";
  finalQuizEnabled: boolean;
  finalQuizQuestionCount: number;
  finalEssayEnabled: boolean;
  finalEssayQuestionCount: number;
  completedActivities: number;
  totalActivities: number;
  dueAt?: string | null;
  autoRegenerate: boolean;
  regenerationIntervalDays?: number | null;
  previousPathId?: number | null;
  nextPathGeneratedAt?: string | null;
  regenerationError?: string | null;
  publishedAt?: string | null;
  completedAt?: string | null;
  generatedAt: string;
  createdAt: string;
  updatedAt: string;
  targetSkills: Array<{
    skillId: number;
    skillName: string;
    currentMastery: number;
    targetMastery: number;
    reason: string;
  }>;
  activities: LearningPathActivity[];
  assessments: Array<{
    assessmentId: number;
    type: "MULTIPLE_CHOICE" | "ESSAY";
    title: string;
    status: "DRAFT" | "PUBLISHED";
    questionCount: number;
    attemptId?: number | null;
    attemptStatus: string;
    percentage?: number | null;
    passed?: boolean | null;
    editable: boolean;
    canReset: boolean;
  }>;
};

export type StudentCourseProgress = {
  studentId: number;
  studentName: string;
  studentEmail: string;
  enrolledAt: string;
  totalLessons: number;
  completedLessons: number;
  lessonCompletionPercentage: number;
  completedQuizCount: number;
  averageQuizScore?: number | null;
  currentClassification: StudentClassification;
  classificationScore?: number | null;
  classificationMasteryAverage?: number | null;
  classificationRecentQuizAverage?: number | null;
  classificationLessonCompletion?: number | null;
  assessedSkillCount: number;
  answeredQuestionCount: number;
  classificationReason: string;
  classificationUpdatedAt?: string | null;
  lessons: Array<{
    lessonId: number;
    moduleTitle: string;
    lessonTitle: string;
    completed: boolean;
    completedAt?: string | null;
  }>;
  quizAttempts: Array<{
    attemptId: number;
    quizId: number;
    quizTitle: string;
    percentage: number;
    passed: boolean;
    durationSeconds: number;
    submittedAt: string;
  }>;
  skills: Array<{
    skillId: number;
    skillName: string;
    masteryScore: number;
    assessmentCount: number;
    correctCount: number;
    incorrectCount: number;
    level: "MASTERED" | "PROFICIENT" | "WEAK" | "VERY_WEAK";
    lastAssessedAt: string;
  }>;
  classificationHistory: Array<{
    id: number;
    previousClassification: StudentClassification;
    currentClassification: StudentClassification;
    overallScore: number;
    masteryAverage: number;
    recentQuizAverage: number;
    lessonCompletionPercentage: number;
    reason: string;
    changedAt: string;
  }>;
};

export type ClassDashboardSummary = {
  essaysProcessing: number;
  essaysWaitingForReview: number;
  essaysReadyToRelease: number;
  promptInjectionSubmissions: number;
  completedPathsWithoutNext: number;
};

export type CourseSkill = {
  id: number;
  courseId: number;
  name: string;
  description?: string | null;
  status: "ACTIVE" | "ARCHIVED";
  source: "TEACHER" | "AI_APPROVED";
  coverages: Array<{
    lessonId: number;
    lessonTitle: string;
    moduleId: number;
    moduleTitle: string;
    documentId?: number | null;
    documentTitle?: string | null;
  }>;
  createdAt: string;
  updatedAt: string;
};

export type SkillSuggestion = {
  id: number;
  courseId: number;
  lessonId: number;
  lessonTitle: string;
  documentId?: number | null;
  documentTitle: string;
  suggestedName: string;
  description?: string | null;
  confidenceScore: number;
  matchType: "EXISTING" | "NEW";
  matchedCourseSkillId?: number | null;
  matchedCourseSkillName?: string | null;
  status: "PENDING" | "APPROVED" | "REJECTED";
  rejectionReason?: string | null;
  reviewedAt?: string | null;
  createdAt: string;
};

export type CourseQuizOption = { id: number; text: string; correct?: boolean | null };
export type CourseQuizQuestion = {
  id: number;
  text: string;
  explanation?: string | null;
  skillId: number;
  skillName: string;
  points: number;
  options: CourseQuizOption[];
};
export type CourseQuiz = {
  id: number;
  courseId: number;
  title: string;
  status: "DRAFT" | "PUBLISHED";
  durationMinutes: number;
  passingScore: number;
  reviewEnabled: boolean;
  questionCount: number;
  attemptUsed: boolean;
  assignedStudentId?: number | null;
  assignedStudentName?: string | null;
  learningPathId?: number | null;
  createdAt: string;
  questions: CourseQuizQuestion[];
};
export type QuizAttemptResult = {
  attemptId: number;
  quizId: number;
  studentId: number;
  studentName: string;
  score: number;
  maxScore: number;
  percentage: number;
  passed: boolean;
  durationSeconds: number;
  submittedAt: string;
  reviewAllowed: boolean;
  skills: Array<{
    skillId: number;
    skillName: string;
    correct: number;
    total: number;
    score: number;
    classification: "MASTERED" | "PROFICIENT" | "WEAK" | "VERY_WEAK";
  }>;
  answerReviews: Array<{
    questionId: number;
    questionText: string;
    selectedOptionId?: number | null;
    selectedOptionText?: string | null;
    correctOptionId: number;
    correctOptionText: string;
    correct: boolean;
    explanation?: string | null;
    skillName?: string | null;
  }>;
};

export type EssayRubricCriterion = {
  id: number;
  name: string;
  description: string;
  skillId: number;
  skillName: string;
  maxPoints: number;
  position: number;
};

export type CourseEssay = {
  id: number;
  title: string;
  status: "DRAFT" | "PUBLISHED";
  durationMinutes: number;
  passingScore: number;
  reviewEnabled: boolean;
  questionCount: number;
  assignedStudentId?: number | null;
  assignedStudentName?: string | null;
  learningPathId?: number | null;
  createdAt: string;
  questions: Array<{
    id: number;
    text: string;
    referenceAnswer?: string | null;
    points: number;
    criteria: EssayRubricCriterion[];
  }>;
};

export type EssayAiMode = "PRESERVE_AND_FILL" | "IMPROVE_AND_COMPLETE";

export type EssayDraftQuestion = {
  text: string;
  referenceAnswer: string;
  criteria: Array<{
    name: string;
    description: string;
    skillId: number;
    maxPoints: number;
  }>;
};

export type EssayDraftResponse = {
  title: string;
  questions: EssayDraftQuestion[];
};

export type EssayGradingStatus =
  | "PENDING_AI"
  | "AI_GRADED"
  | "AI_FAILED"
  | "MANUAL_GRADING"
  | "TEACHER_EDITED"
  | "APPROVED"
  | "RELEASED";

export type EssayCriterionGrade = {
  id: number;
  criterionId: number;
  criterionName: string;
  criterionDescription: string;
  skillId: number;
  skillName: string;
  maxPoints: number;
  aiScore: number;
  finalScore: number;
  aiReason: string;
  finalReason: string;
  aiEvidence?: string | null;
  finalEvidence?: string | null;
  aiImprovement?: string | null;
  finalImprovement?: string | null;
  aiConfidence: number;
  teacherNote?: string | null;
  edited: boolean;
};

export type EssaySubmission = {
  attemptId: number;
  essayId: number;
  essayTitle: string;
  studentId: number;
  studentName: string;
  status: string;
  score?: number | null;
  maxScore?: number | null;
  percentage?: number | null;
  passed?: boolean | null;
  durationSeconds?: number | null;
  startedAt: string;
  submittedAt?: string | null;
  aiRetryCount: number;
  aiQueuedAt?: string | null;
  aiStartedAt?: string | null;
  aiFinishedAt?: string | null;
  aiError?: string | null;
  released: boolean;
  reviewAllowed: boolean;
  answers: Array<{
    answerId: number;
    questionId: number;
    questionText: string;
    referenceAnswer?: string | null;
    answerText: string;
    maxPoints: number;
    grading?: {
      id: number;
      status: EssayGradingStatus;
      aiTotalScore: number;
      finalTotalScore: number;
      aiOverallFeedback: string;
      finalOverallFeedback: string;
      aiConfidence: number;
      modelName?: string | null;
      errorMessage?: string | null;
      promptInjectionDetected: boolean;
      promptInjectionRiskLevel: "NONE" | "MEDIUM" | "HIGH";
      promptInjectionSignals: string[];
      gradedAt?: string | null;
      reviewedAt?: string | null;
      releasedAt?: string | null;
      criteria: EssayCriterionGrade[];
    } | null;
  }>;
};

export type EssayRosterItem = {
  studentId: number;
  studentName: string;
  studentEmail: string;
  attemptId?: number | null;
  status: string;
  startedAt?: string | null;
  submittedAt?: string | null;
  durationSeconds?: number | null;
  score?: number | null;
  maxScore?: number | null;
  percentage?: number | null;
  passed?: boolean | null;
  aiRetryCount: number;
  aiQueuedAt?: string | null;
  aiStartedAt?: string | null;
  aiFinishedAt?: string | null;
  aiError?: string | null;
  canQueue: boolean;
};

export type QuizAttemptStatus = {
  studentId: number;
  studentName: string;
  studentEmail: string;
  attemptId?: number | null;
  status: string;
  percentage?: number | null;
  startedAt?: string | null;
  submittedAt?: string | null;
  canReset: boolean;
};

export type CourseModuleInput = {
  title: string;
  description?: string;
};

export type CourseLessonInput = {
  title: string;
  description?: string;
  contentType: LessonContentType;
  contentText?: string;
  resourceUrl?: string;
  documentId?: number;
};

export type RegistrationAccountType = "STUDENT" | "TEACHER";

export const learningApi = {
  getTeachingCourses: () =>
    apiClient.get<Course[]>("/api/learning/courses/teaching"),

  getAvailableCourses: () =>
    apiClient.get<Course[]>("/api/learning/courses/available"),

  getEnrolledCourses: () =>
    apiClient.get<Course[]>("/api/learning/courses/enrolled"),

  getCourse: (courseId: number) =>
    apiClient.get<Course>(`/api/learning/courses/${courseId}`),

  createCourse: (data: {
    title: string;
    description?: string;
    enrollmentPassword: string;
  }) => apiClient.post<Course>("/api/learning/courses", data),

  updateCourse: (
    courseId: number,
    data: { title: string; description?: string },
  ) =>
    apiClient.put<Course>(`/api/learning/courses/${courseId}`, data),

  updateStatus: (courseId: number, status: CourseStatus) =>
    apiClient.patch<Course>(`/api/learning/courses/${courseId}/status`, {
      status,
    }),

  updateEnrollmentPassword: (courseId: number, newEnrollmentPassword: string) =>
    apiClient.patch<Course>(
      `/api/learning/courses/${courseId}/enrollment-password`,
      { newEnrollmentPassword },
    ),

  joinCourse: (courseId: number, enrollmentPassword: string) =>
    apiClient.post<CourseEnrollment>(
      `/api/learning/courses/${courseId}/join`,
      { enrollmentPassword },
    ),

  getLearners: (courseId: number) =>
    apiClient.get<CourseEnrollment[]>(
      `/api/learning/courses/${courseId}/learners`,
    ),

  getLearnerProgress: (courseId: number, studentId: number) =>
    apiClient.get<StudentCourseProgress>(
      `/api/learning/courses/${courseId}/learners/${studentId}/progress`,
    ),

  getClassProgress: (courseId: number) =>
    apiClient.get<StudentCourseProgress[]>(
      `/api/learning/courses/${courseId}/learners/progress`,
    ),

  getClassDashboardSummary: (courseId: number) =>
    apiClient.get<ClassDashboardSummary>(
      `/api/learning/courses/${courseId}/learners/dashboard`,
    ),

  getLearningStrategies: (courseId: number) =>
    apiClient.get<CourseLearningStrategy[]>(
      `/api/learning/courses/${courseId}/learning-strategies`,
    ),

  updateLearningStrategy: (
    courseId: number,
    classification: Exclude<StudentClassification, "UNASSESSED">,
    data: Omit<
      CourseLearningStrategy,
      "id" | "courseId" | "classification" | "createdAt" | "updatedAt"
    >,
  ) =>
    apiClient.put<CourseLearningStrategy>(
      `/api/learning/courses/${courseId}/learning-strategies/${classification}`,
      data,
    ),

  getClassificationGroups: (courseId: number) =>
    apiClient.get<CourseClassificationOverview>(
      `/api/learning/courses/${courseId}/classification-groups`,
    ),

  getLearningPaths: (courseId: number, studentId?: number) =>
    apiClient.get<LearningPath[]>(
      `/api/learning/courses/${courseId}/learning-paths`,
      studentId ? { params: { studentId } } : undefined,
    ),

  generateLearningPath: (
    courseId: number,
    data: {
      studentId: number;
      scopeType: "MODULE" | "COURSE";
      scopeId?: number;
      dueAt?: string;
      autoRegenerate?: boolean;
      regenerationIntervalDays?: number;
    },
  ) =>
    apiClient.post<LearningPath>(
      `/api/learning/courses/${courseId}/learning-paths/generate`,
      data,
    ),

  updateLearningPath: (
    courseId: number,
    pathId: number,
    data: {
      title: string;
      rationale: string;
      targetMastery: number;
      dueAt?: string;
      autoRegenerate?: boolean;
      regenerationIntervalDays?: number;
      activities: Array<{
        type: "REVIEW" | "STANDARD" | "CHALLENGE";
        title: string;
        objective: string;
        instructions: string;
        completionCriteria: string;
        skillIds: number[];
        sourceChunkIds: number[];
      }>;
    },
  ) =>
    apiClient.put<LearningPath>(
      `/api/learning/courses/${courseId}/learning-paths/${pathId}`,
      data,
    ),

  publishLearningPath: (courseId: number, pathId: number) =>
    apiClient.post<LearningPath>(
      `/api/learning/courses/${courseId}/learning-paths/${pathId}/publish`,
    ),

  deleteLearningPath: (courseId: number, pathId: number) =>
    apiClient.delete<void>(
      `/api/learning/courses/${courseId}/learning-paths/${pathId}`,
    ),

  completeLearningPathActivity: (
    courseId: number,
    pathId: number,
    activityId: number,
  ) =>
    apiClient.post<LearningPath>(
      `/api/learning/courses/${courseId}/learning-paths/${pathId}/activities/${activityId}/complete`,
    ),

  resetLearningPathAssessment: (
    courseId: number,
    pathId: number,
    assessmentId: number,
  ) =>
    apiClient.post<LearningPath>(
      `/api/learning/courses/${courseId}/learning-paths/${pathId}/assessments/${assessmentId}/reset`,
    ),

  getCourseContent: (courseId: number) =>
    apiClient.get<CourseModule[]>(
      `/api/learning/courses/${courseId}/content`,
    ),

  createModule: (courseId: number, data: CourseModuleInput) =>
    apiClient.post<CourseModule>(
      `/api/learning/courses/${courseId}/modules`,
      data,
    ),

  updateModule: (
    courseId: number,
    moduleId: number,
    data: CourseModuleInput,
  ) =>
    apiClient.put<CourseModule>(
      `/api/learning/courses/${courseId}/modules/${moduleId}`,
      data,
    ),

  deleteModule: (courseId: number, moduleId: number) =>
    apiClient.delete<void>(
      `/api/learning/courses/${courseId}/modules/${moduleId}`,
    ),

  moveModule: (courseId: number, moduleId: number, position: number) =>
    apiClient.patch<CourseModule[]>(
      `/api/learning/courses/${courseId}/modules/${moduleId}/position`,
      { position },
    ),

  createLesson: (
    courseId: number,
    moduleId: number,
    data: CourseLessonInput,
  ) =>
    apiClient.post<CourseLesson>(
      `/api/learning/courses/${courseId}/modules/${moduleId}/lessons`,
      data,
    ),

  updateLesson: (
    courseId: number,
    moduleId: number,
    lessonId: number,
    data: CourseLessonInput,
  ) =>
    apiClient.put<CourseLesson>(
      `/api/learning/courses/${courseId}/modules/${moduleId}/lessons/${lessonId}`,
      data,
    ),

  deleteLesson: (
    courseId: number,
    moduleId: number,
    lessonId: number,
  ) =>
    apiClient.delete<void>(
      `/api/learning/courses/${courseId}/modules/${moduleId}/lessons/${lessonId}`,
    ),

  moveLesson: (
    courseId: number,
    moduleId: number,
    lessonId: number,
    position: number,
  ) =>
    apiClient.patch<CourseModule>(
      `/api/learning/courses/${courseId}/modules/${moduleId}/lessons/${lessonId}/position`,
      { position },
    ),

  updateLessonStatus: (
    courseId: number,
    moduleId: number,
    lessonId: number,
    status: LessonStatus,
  ) =>
    apiClient.patch<CourseLesson>(
      `/api/learning/courses/${courseId}/modules/${moduleId}/lessons/${lessonId}/status`,
      { status },
    ),

  retryLessonSkillExtraction: (
    courseId: number,
    moduleId: number,
    lessonId: number,
  ) =>
    apiClient.post<CourseLesson>(
      `/api/learning/courses/${courseId}/modules/${moduleId}/lessons/${lessonId}/skill-extraction/retry`,
    ),

  completeLesson: (lessonId: number) =>
    apiClient.post<CourseProgress>(
      `/api/learning/lessons/${lessonId}/completion`,
    ),

  markLessonIncomplete: (lessonId: number) =>
    apiClient.delete<CourseProgress>(
      `/api/learning/lessons/${lessonId}/completion`,
    ),

  getCourseProgress: (courseId: number) =>
    apiClient.get<CourseProgress>(
      `/api/learning/courses/${courseId}/progress`,
    ),

  getCourseSkills: (courseId: number) =>
    apiClient.get<CourseSkill[]>(
      `/api/learning/courses/${courseId}/skills`,
    ),

  createCourseSkill: (
    courseId: number,
    data: { name: string; description?: string; lessonIds?: number[] },
  ) =>
    apiClient.post<CourseSkill>(
      `/api/learning/courses/${courseId}/skills`,
      data,
    ),

  updateCourseSkill: (
    courseId: number,
    skillId: number,
    data: { name: string; description?: string; lessonIds?: number[] },
  ) =>
    apiClient.put<CourseSkill>(
      `/api/learning/courses/${courseId}/skills/${skillId}`,
      data,
    ),

  archiveCourseSkill: (courseId: number, skillId: number) =>
    apiClient.delete<void>(
      `/api/learning/courses/${courseId}/skills/${skillId}`,
    ),

  getSkillSuggestions: (courseId: number) =>
    apiClient.get<SkillSuggestion[]>(
      `/api/learning/courses/${courseId}/skill-suggestions`,
    ),

  acceptSkillSuggestion: (
    courseId: number,
    suggestionId: number,
    data: { name?: string; description?: string } = {},
  ) =>
    apiClient.post<CourseSkill>(
      `/api/learning/courses/${courseId}/skill-suggestions/${suggestionId}/accept`,
      data,
    ),

  rejectSkillSuggestion: (
    courseId: number,
    suggestionId: number,
    reason?: string,
  ) =>
    apiClient.post<SkillSuggestion>(
      `/api/learning/courses/${courseId}/skill-suggestions/${suggestionId}/reject`,
      { reason },
    ),

  getCourseQuizzes: (courseId: number) =>
    apiClient.get<CourseQuiz[]>(`/api/learning/courses/${courseId}/quizzes`),

  createManualCourseQuiz: (courseId: number, data: {
    title: string;
    durationMinutes: number;
    passingScore: number;
    assignedStudentId?: number;
    learningPathId?: number;
    questions: Array<{
      text: string;
      explanation?: string;
      skillId: number;
      points: number;
      options: Array<{ text: string; correct: boolean }>;
    }>;
  }) => apiClient.post<CourseQuiz>(
    `/api/learning/courses/${courseId}/quizzes/manual`, data,
  ),

  generateCourseQuiz: (
    courseId: number,
    data: {
      scopeType: "LESSON" | "MODULE" | "COURSE";
      scopeId?: number;
      questionCount: number;
      difficulty: "EASY" | "MEDIUM" | "HARD";
      assignedStudentId?: number;
      learningPathId?: number;
    },
  ) => apiClient.post<CourseQuiz>(
    `/api/learning/courses/${courseId}/quizzes/generate`, data,
  ),

  publishCourseQuiz: (courseId: number, quizId: number) =>
    apiClient.post<CourseQuiz>(
      `/api/learning/courses/${courseId}/quizzes/${quizId}/publish`,
    ),

  deleteCourseQuiz: (courseId: number, quizId: number) =>
    apiClient.delete<void>(
      `/api/learning/courses/${courseId}/quizzes/${quizId}`,
    ),

  updateCourseQuiz: (
    courseId: number,
    quizId: number,
    data: {
      title: string;
      durationMinutes: number;
      passingScore: number;
      questions: Array<{
        text: string;
        explanation?: string;
        skillId: number;
        points: number;
        options: Array<{ text: string; correct: boolean }>;
      }>;
    },
  ) =>
    apiClient.put<CourseQuiz>(
      `/api/learning/courses/${courseId}/quizzes/${quizId}`,
      data,
    ),

  setCourseQuizReview: (courseId: number, quizId: number, enabled: boolean) =>
    apiClient.patch<CourseQuiz>(
      `/api/learning/courses/${courseId}/quizzes/${quizId}/review?enabled=${enabled}`,
    ),

  startCourseQuiz: (courseId: number, quizId: number) =>
    apiClient.post<{
      attemptId: number;
      startedAt: string;
      expiresAt: string;
      quiz: CourseQuiz;
    }>(`/api/learning/courses/${courseId}/quizzes/${quizId}/attempts`),

  submitCourseQuiz: (
    courseId: number,
    quizId: number,
    attemptId: number,
    answers: Array<{ questionId: number; optionId?: number }>,
  ) => apiClient.post<QuizAttemptResult>(
    `/api/learning/courses/${courseId}/quizzes/${quizId}/attempts/${attemptId}/submit`,
    { answers },
  ),

  cancelCourseQuizAttempt: (
    courseId: number,
    quizId: number,
    attemptId: number,
  ) => apiClient.post<void>(
    `/api/learning/courses/${courseId}/quizzes/${quizId}/attempts/${attemptId}/cancel`,
  ),

  resetCourseQuizAttempt: (
    courseId: number,
    quizId: number,
    attemptId: number,
  ) => apiClient.post<void>(
    `/api/learning/courses/${courseId}/quizzes/${quizId}/attempts/${attemptId}/reset`,
  ),

  getCourseQuizAttemptStatuses: (courseId: number, quizId: number) =>
    apiClient.get<QuizAttemptStatus[]>(
      `/api/learning/courses/${courseId}/quizzes/${quizId}/attempt-statuses`,
    ),

  getCourseQuizResults: (courseId: number, quizId: number) =>
    apiClient.get<QuizAttemptResult[]>(
      `/api/learning/courses/${courseId}/quizzes/${quizId}/results`,
    ),

  getMyCourseQuizAttempts: (courseId: number) =>
    apiClient.get<QuizAttemptResult[]>(
      `/api/learning/courses/${courseId}/quizzes/my-attempts`,
    ),

  getCourseEssays: (courseId: number) =>
    apiClient.get<CourseEssay[]>(`/api/learning/courses/${courseId}/essays`),

  createCourseEssay: (
    courseId: number,
    data: {
      title: string;
      durationMinutes: number;
      passingScore: number;
      reviewEnabled: boolean;
      assignedStudentId?: number;
      learningPathId?: number;
      questions: Array<{
        text: string;
        referenceAnswer: string;
        criteria: Array<{
          name: string;
          description: string;
          skillId: number;
          maxPoints: number;
        }>;
      }>;
    },
  ) =>
    apiClient.post<CourseEssay>(
      `/api/learning/courses/${courseId}/essays`,
      data,
    ),

  generateCourseEssayDraft: (
    courseId: number,
    data: {
      scopeType: "LESSON" | "MODULE" | "COURSE";
      scopeId?: number;
      mode: EssayAiMode;
      questionCount: number;
      difficulty: "EASY" | "MEDIUM" | "HARD";
      title?: string;
      questions: Array<{
        text?: string;
        referenceAnswer?: string;
        criteria: Array<{
          name?: string;
          description?: string;
          skillId?: number;
          maxPoints?: number;
        }>;
      }>;
    },
  ) => apiClient.post<EssayDraftResponse>(
    `/api/learning/courses/${courseId}/essays/generate-draft`,
    data,
  ),

  publishCourseEssay: (courseId: number, essayId: number) =>
    apiClient.post<CourseEssay>(
      `/api/learning/courses/${courseId}/essays/${essayId}/publish`,
    ),

  deleteCourseEssay: (courseId: number, essayId: number) =>
    apiClient.delete<void>(
      `/api/learning/courses/${courseId}/essays/${essayId}`,
    ),

  updateCourseEssay: (
    courseId: number,
    essayId: number,
    data: {
      title: string;
      durationMinutes: number;
      passingScore: number;
      reviewEnabled: boolean;
      questions: Array<{
        text: string;
        referenceAnswer: string;
        criteria: Array<{
          name: string;
          description: string;
          skillId: number;
          maxPoints: number;
        }>;
      }>;
    },
  ) =>
    apiClient.put<CourseEssay>(
      `/api/learning/courses/${courseId}/essays/${essayId}`,
      data,
    ),

  startCourseEssay: (courseId: number, essayId: number) =>
    apiClient.post<{
      attemptId: number;
      startedAt: string;
      expiresAt: string;
      essay: CourseEssay;
    }>(`/api/learning/courses/${courseId}/essays/${essayId}/attempts`),

  submitCourseEssay: (
    courseId: number,
    essayId: number,
    attemptId: number,
    answers: Array<{ questionId: number; text: string }>,
  ) =>
    apiClient.post<EssaySubmission>(
      `/api/learning/courses/${courseId}/essays/${essayId}/attempts/${attemptId}/submit`,
      { answers },
    ),

  cancelCourseEssayAttempt: (
    courseId: number,
    essayId: number,
    attemptId: number,
  ) => apiClient.post<void>(
    `/api/learning/courses/${courseId}/essays/${essayId}/attempts/${attemptId}/cancel`,
  ),

  resetCourseEssayAttempt: (
    courseId: number,
    essayId: number,
    attemptId: number,
  ) => apiClient.post<void>(
    `/api/learning/courses/${courseId}/essays/${essayId}/attempts/${attemptId}/reset`,
  ),

  getCourseEssaySubmissions: (courseId: number, essayId: number) =>
    apiClient.get<EssaySubmission[]>(
      `/api/learning/courses/${courseId}/essays/${essayId}/submissions`,
    ),

  getCourseEssayRoster: (courseId: number, essayId: number) =>
    apiClient.get<EssayRosterItem[]>(
      `/api/learning/courses/${courseId}/essays/${essayId}/roster`,
    ),

  queueCourseEssayGrading: (
    courseId: number,
    essayId: number,
    attemptIds: number[],
  ) =>
    apiClient.post<{
      accepted: number;
      skipped: number;
      attempts: Array<{
        attemptId: number;
        status: string;
        reason?: string | null;
      }>;
    }>(
      `/api/learning/courses/${courseId}/essays/${essayId}/ai-grading/queue`,
      { attemptIds },
    ),

  startManualCourseEssayGrading: (
    courseId: number,
    essayId: number,
    attemptId: number,
  ) =>
    apiClient.post<EssaySubmission>(
      `/api/learning/courses/${courseId}/essays/${essayId}/submissions/${attemptId}/manual-grading`,
    ),

  updateCourseEssayGrading: (
    courseId: number,
    essayId: number,
    attemptId: number,
    data: {
      answers: Array<{
        gradingResultId: number;
        finalOverallFeedback: string;
        revisionNote?: string;
        criteria: Array<{
          criterionGradeId: number;
          finalScore: number;
          finalReason: string;
          finalEvidence?: string;
          finalImprovement?: string;
          teacherNote?: string;
        }>;
      }>;
    },
  ) =>
    apiClient.put<EssaySubmission>(
      `/api/learning/courses/${courseId}/essays/${essayId}/submissions/${attemptId}/grading`,
      data,
    ),

  reopenCourseEssayGrading: (
    courseId: number,
    essayId: number,
    attemptId: number,
  ) =>
    apiClient.post<EssaySubmission>(
      `/api/learning/courses/${courseId}/essays/${essayId}/submissions/${attemptId}/reopen`,
    ),

  approveCourseEssayGrading: (
    courseId: number,
    essayId: number,
    attemptId: number,
  ) =>
    apiClient.post<EssaySubmission>(
      `/api/learning/courses/${courseId}/essays/${essayId}/submissions/${attemptId}/approve`,
    ),

  releaseCourseEssayGrading: (
    courseId: number,
    essayId: number,
    attemptId: number,
  ) =>
    apiClient.post<EssaySubmission>(
      `/api/learning/courses/${courseId}/essays/${essayId}/submissions/${attemptId}/release`,
    ),

  getMyCourseEssaySubmissions: (courseId: number) =>
    apiClient.get<EssaySubmission[]>(
      `/api/learning/courses/${courseId}/essays/my-submissions`,
    ),
};

export const getLearningRole = (): "TEACHER" | "STUDENT" => {
  let role = localStorage.getItem("role") || "";
  try {
    role = JSON.parse(localStorage.getItem("user") || "{}").role || role;
  } catch {
    // Fall back to the standalone role value.
  }
  return role.toUpperCase().replace("ROLE_", "") === "TEACHER"
    ? "TEACHER"
    : "STUDENT";
};

export const getLearningErrorMessage = (
  error: any,
  fallback: string,
): string =>
  error?.response?.data?.message ||
  error?.response?.data?.error ||
  error?.message ||
  fallback;
