import { useCallback, useEffect, useRef, useState } from "react";
import {
  AlertTriangle,
  Bot,
  CalendarDays,
  CheckCircle2,
  ClipboardCheck,
  Clock3,
  Eye,
  FilePenLine,
  Plus,
  RefreshCw,
  Save,
  Search,
  Send,
  Sparkles,
  Trash2,
  X,
} from "lucide-react";
import { toast } from "sonner";
import {
  getLearningErrorMessage,
  learningApi,
  type CourseEssay,
  type CourseModule,
  type CourseSkill,
  type EssayAiMode,
  type EssayRosterItem,
  type EssaySubmission,
} from "../../services/learningApi";
import {
  matchesCreatedDate,
  normalizeSearch,
  type DateFilter,
} from "./learningFilters";

type DraftCriterion = {
  name: string;
  description: string;
  skillId: number;
  maxPoints: number;
};

type DraftQuestion = {
  text: string;
  referenceAnswer: string;
  criteria: DraftCriterion[];
};

const blankCriterion = (skillId = 0): DraftCriterion => ({
  name: "",
  description: "",
  skillId,
  maxPoints: 10,
});

const blankQuestion = (skillId = 0): DraftQuestion => ({
  text: "",
  referenceAnswer: "",
  criteria: [blankCriterion(skillId)],
});

const fieldClass =
  "w-full rounded-xl border border-slate-200 bg-white px-3 py-2.5 text-sm outline-none transition focus:border-blue-500 focus:ring-4 focus:ring-blue-500/10 dark:border-slate-700 dark:bg-slate-900";

const formatRemaining = (seconds: number) => {
  const safe = Math.max(0, seconds);
  return `${String(Math.floor(safe / 60)).padStart(2, "0")}:${String(safe % 60).padStart(2, "0")}`;
};

const statusStyle = (status: string) => {
  if (status === "RELEASED") return "bg-emerald-50 text-emerald-700";
  if (status === "GRADED" || status === "APPROVED" || status === "NEEDS_REVIEW") {
    return "bg-blue-50 text-blue-700";
  }
  if (status === "AI_FAILED") return "bg-rose-50 text-rose-700";
  if (status === "NOT_STARTED") return "bg-slate-100 text-slate-600";
  if (status === "AI_GRADING") return "bg-violet-50 text-violet-700";
  return "bg-amber-50 text-amber-700";
};

const statusLabel = (status: string) => {
  const labels: Record<string, string> = {
    NOT_STARTED: "Chưa làm",
    IN_PROGRESS: "Đang làm",
    CANCELLED: "Đã thoát · Bài bị hủy",
    SUBMITTED: "Đã nộp · Chưa gửi AI",
    AI_QUEUED: "Đang chờ AI",
    AI_GRADING: "AI đang chấm",
    NEEDS_REVIEW: "Chờ Teacher duyệt",
    AI_FAILED: "AI chấm lỗi",
    GRADED: "Đã duyệt",
    RELEASED: "Đã công bố",
  };
  return labels[status] || status;
};

export function CourseEssayPanel({
  courseId,
  isTeacher,
  onlyAssessmentId,
  embedded = false,
  splitView = false,
}: {
  courseId: number;
  isTeacher: boolean;
  onlyAssessmentId?: number;
  embedded?: boolean;
  splitView?: boolean;
}) {
  const [essays, setEssays] = useState<CourseEssay[]>([]);
  const [skills, setSkills] = useState<CourseSkill[]>([]);
  const [modules, setModules] = useState<CourseModule[]>([]);
  const [history, setHistory] = useState<EssaySubmission[]>([]);
  const [editor, setEditor] = useState(false);
  const [editingEssayId, setEditingEssayId] = useState<number | null>(null);
  const [title, setTitle] = useState("");
  const [duration, setDuration] = useState(45);
  const [passing, setPassing] = useState(60);
  const [reviewEnabled, setReviewEnabled] = useState(true);
  const [questions, setQuestions] = useState<DraftQuestion[]>([]);
  const [creationMethod, setCreationMethod] = useState<"MANUAL" | "AI">("MANUAL");
  const [scopeType, setScopeType] = useState<"LESSON" | "MODULE" | "COURSE">("LESSON");
  const [scopeId, setScopeId] = useState<number | undefined>();
  const [aiMode, setAiMode] = useState<EssayAiMode>("PRESERVE_AND_FILL");
  const [aiQuestionCount, setAiQuestionCount] = useState(3);
  const [aiDifficulty, setAiDifficulty] = useState<"EASY" | "MEDIUM" | "HARD">("MEDIUM");
  const [working, setWorking] = useState(false);
  const [searchStudent, setSearchStudent] = useState("");
  const [dateFilter, setDateFilter] = useState<DateFilter>("ALL");
  const [customFrom, setCustomFrom] = useState("");
  const [customTo, setCustomTo] = useState("");
  const [submissionsFor, setSubmissionsFor] = useState<CourseEssay | null>(null);
  const [submissions, setSubmissions] = useState<EssaySubmission[]>([]);
  const [roster, setRoster] = useState<EssayRosterItem[]>([]);
  const [selectedAttempts, setSelectedAttempts] = useState<Set<number>>(
    new Set(),
  );
  const [reviewing, setReviewing] = useState<EssaySubmission | null>(null);
  const [active, setActive] = useState<{
    attemptId: number;
    expiresAt: string;
    essay: CourseEssay;
  } | null>(null);
  const [remainingSeconds, setRemainingSeconds] = useState(0);
  const [studentAnswers, setStudentAnswers] = useState<Record<number, string>>({});
  const studentAnswersRef = useRef<Record<number, string>>({});
  const finishedAttemptRef = useRef<number | null>(null);
  const autoSubmittingRef = useRef(false);
  const submittingRef = useRef(false);

  studentAnswersRef.current = studentAnswers;

  const load = useCallback(async () => {
    try {
      const [essayResponse, extraResponse, contentResponse] = await Promise.all([
        learningApi.getCourseEssays(courseId),
        isTeacher
          ? learningApi.getCourseSkills(courseId)
          : learningApi.getMyCourseEssaySubmissions(courseId),
        isTeacher
          ? learningApi.getCourseContent(courseId)
          : Promise.resolve({ data: [] as CourseModule[] }),
      ]);
      setEssays(essayResponse.data || []);
      if (isTeacher) {
        setSkills(
          ((extraResponse.data || []) as CourseSkill[]).filter(
            (skill) => skill.status === "ACTIVE",
          ),
        );
        setModules(contentResponse.data || []);
      } else {
        setHistory((extraResponse.data || []) as EssaySubmission[]);
      }
    } catch (error) {
      toast.error(
        getLearningErrorMessage(error, "Không thể tải bài kiểm tra tự luận."),
      );
    }
  }, [courseId, isTeacher]);

  useEffect(() => {
    void load();
  }, [load]);

  useEffect(() => {
    if (isTeacher) return;
    const timer = window.setInterval(() => void load(), 5000);
    return () => window.clearInterval(timer);
  }, [isTeacher, load]);

  const openEditor = (method: "MANUAL" | "AI") => {
    if (!skills.length) {
      toast.error("Hãy tạo ít nhất một Course Skill trước khi tạo bài tự luận.");
      return;
    }
    setTitle("");
    setEditingEssayId(null);
    setDuration(45);
    setPassing(60);
    setReviewEnabled(true);
    setQuestions([blankQuestion(skills[0].id)]);
    setCreationMethod(method);
    setAiMode("PRESERVE_AND_FILL");
    setAiQuestionCount(3);
    setAiDifficulty("MEDIUM");
    const firstLessonId = modules.flatMap((module) => module.lessons)[0]?.id;
    setScopeType(firstLessonId ? "LESSON" : "COURSE");
    setScopeId(firstLessonId);
    setEditor(true);
  };

  const openEssayEditor = (essay: CourseEssay) => {
    setEditingEssayId(essay.id);
    setTitle(essay.title);
    setDuration(essay.durationMinutes);
    setPassing(essay.passingScore);
    setReviewEnabled(essay.reviewEnabled);
    setCreationMethod("MANUAL");
    setQuestions(
      essay.questions.map((question) => ({
        text: question.text,
        referenceAnswer: question.referenceAnswer || "",
        criteria: question.criteria.map((criterion) => ({
          name: criterion.name,
          description: criterion.description,
          skillId: criterion.skillId,
          maxPoints: criterion.maxPoints,
        })),
      })),
    );
    setEditor(true);
  };

  const updateQuestion = (index: number, patch: Partial<DraftQuestion>) =>
    setQuestions((current) =>
      current.map((question, questionIndex) =>
        questionIndex === index ? { ...question, ...patch } : question,
      ),
    );

  const updateCriterion = (
    questionIndex: number,
    criterionIndex: number,
    patch: Partial<DraftCriterion>,
  ) =>
    setQuestions((current) =>
      current.map((question, index) =>
        index !== questionIndex
          ? question
          : {
              ...question,
              criteria: question.criteria.map((criterion, innerIndex) =>
                innerIndex === criterionIndex
                  ? { ...criterion, ...patch }
                  : criterion,
              ),
            },
      ),
    );

  const createEssay = async () => {
    const invalid =
      !title.trim() ||
      questions.some(
        (question) =>
          !question.text.trim() ||
          !question.referenceAnswer.trim() ||
          question.criteria.some(
            (criterion) =>
              !criterion.name.trim() ||
              !criterion.description.trim() ||
              !criterion.skillId ||
              criterion.maxPoints < 1,
          ),
      );
    if (invalid) {
      toast.error("Vui lòng nhập đầy đủ đề bài, đáp án tham khảo và rubric.");
      return;
    }
    if (
      questions.some(
        (question) =>
          question.criteria.reduce(
            (sum, criterion) => sum + criterion.maxPoints,
            0,
          ) > 100,
      )
    ) {
      toast.error("Tổng điểm rubric của mỗi câu không được vượt quá 100.");
      return;
    }
    setWorking(true);
    try {
      if (editingEssayId) {
        await learningApi.updateCourseEssay(courseId, editingEssayId, {
          title: title.trim(),
          durationMinutes: duration,
          passingScore: passing,
          reviewEnabled,
          questions,
        });
      } else {
        await learningApi.createCourseEssay(courseId, {
          title: title.trim(),
          durationMinutes: duration,
          passingScore: passing,
          reviewEnabled,
          questions,
        });
      }
      setEditor(false);
      toast.success(
        editingEssayId
          ? "Đã lưu chỉnh sửa bài tự luận."
          : "Đã tạo bản nháp bài tự luận.",
      );
      await load();
    } catch (error) {
      toast.error(
        getLearningErrorMessage(error, "Không thể tạo bài tự luận."),
      );
    } finally {
      setWorking(false);
    }
  };

  const generateEssayDraft = async () => {
    if (scopeType !== "COURSE" && !scopeId) {
      toast.error("Hãy chọn Lesson hoặc Module làm nguồn kiến thức.");
      return;
    }
    const preparedQuestions = questions.map((question) => ({
        text: question.text.trim() || undefined,
        referenceAnswer: question.referenceAnswer.trim() || undefined,
        criteria: question.criteria
          .filter((criterion) =>
            !!criterion.name.trim() || !!criterion.description.trim())
          .map((criterion) => ({
            name: criterion.name.trim() || undefined,
            description: criterion.description.trim() || undefined,
            skillId: criterion.skillId || undefined,
            maxPoints: criterion.maxPoints || undefined,
          })),
      }));
    let lastProvidedQuestion = -1;
    preparedQuestions.forEach((question, index) => {
      if (question.text || question.referenceAnswer || question.criteria.length > 0) {
        lastProvidedQuestion = index;
      }
    });
    const teacherQuestions = lastProvidedQuestion < 0
      ? []
      : preparedQuestions.slice(0, lastProvidedQuestion + 1);
    setWorking(true);
    try {
      const response = await learningApi.generateCourseEssayDraft(courseId, {
        scopeType,
        scopeId: scopeType === "COURSE" ? undefined : scopeId,
        mode: aiMode,
        questionCount: Math.max(aiQuestionCount, teacherQuestions.length),
        difficulty: aiDifficulty,
        title: title.trim() || undefined,
        questions: teacherQuestions,
      });
      setTitle(response.data.title);
      setQuestions(response.data.questions);
      setAiQuestionCount(response.data.questions.length);
      toast.success(
        "AI đã tạo bản nháp. Bạn có thể sửa tên, thời gian, câu hỏi, đáp án và rubric trước khi lưu.",
      );
    } catch (error) {
      toast.error(
        getLearningErrorMessage(error, "AI không thể tạo bản nháp tự luận."),
      );
    } finally {
      setWorking(false);
    }
  };

  const publish = async (essay: CourseEssay) => {
    setWorking(true);
    try {
      await learningApi.publishCourseEssay(courseId, essay.id);
      toast.success("Đã phát hành bài tự luận cho học sinh.");
      await load();
    } catch (error) {
      toast.error(
        getLearningErrorMessage(error, "Không thể phát hành bài tự luận."),
      );
    } finally {
      setWorking(false);
    }
  };

  const deleteEssay = async (essay: CourseEssay) => {
    if (essay.status !== "DRAFT") return;
    if (!window.confirm(`Xóa bản nháp "${essay.title}"?`)) return;
    setWorking(true);
    try {
      await learningApi.deleteCourseEssay(courseId, essay.id);
      toast.success("Đã xóa bản nháp tự luận.");
      await load();
    } catch (error) {
      toast.error(
        getLearningErrorMessage(error, "Không thể xóa bài tự luận."),
      );
    } finally {
      setWorking(false);
    }
  };

  const refreshSubmissionWorkspace = useCallback(async (
    essay: CourseEssay,
    showError = true,
  ) => {
    try {
      const [response, rosterResponse] = await Promise.all([
        learningApi.getCourseEssaySubmissions(courseId, essay.id),
        learningApi.getCourseEssayRoster(courseId, essay.id),
      ]);
      setSubmissions(response.data || []);
      setRoster(rosterResponse.data || []);
    } catch (error) {
      if (showError) {
        toast.error(
          getLearningErrorMessage(error, "Không thể tải danh sách lớp."),
        );
      }
    }
  }, [courseId]);

  const openSubmissions = async (essay: CourseEssay) => {
    setSelectedAttempts(new Set());
    setSubmissionsFor(essay);
    await refreshSubmissionWorkspace(essay);
  };

  useEffect(() => {
    if (!isTeacher || !submissionsFor) return;
    const timer = window.setInterval(() => {
      void refreshSubmissionWorkspace(submissionsFor, false);
    }, 4000);
    return () => window.clearInterval(timer);
  }, [isTeacher, refreshSubmissionWorkspace, submissionsFor]);

  const toggleAttempt = (attemptId: number) =>
    setSelectedAttempts((current) => {
      const next = new Set(current);
      if (next.has(attemptId)) next.delete(attemptId);
      else next.add(attemptId);
      return next;
    });

  const queueSelected = async () => {
    if (!submissionsFor || !selectedAttempts.size) {
      toast.error("Hãy chọn ít nhất một bài đã nộp.");
      return;
    }
    setWorking(true);
    try {
      const response = await learningApi.queueCourseEssayGrading(
        courseId,
        submissionsFor.id,
        [...selectedAttempts],
      );
      toast.success(
        `Đã đưa ${response.data.accepted} bài vào hàng đợi AI${
          response.data.skipped
            ? `, bỏ qua ${response.data.skipped} bài không hợp lệ`
            : ""
        }.`,
      );
      setSelectedAttempts(new Set());
      await refreshSubmissionWorkspace(submissionsFor);
    } catch (error) {
      toast.error(
        getLearningErrorMessage(error, "Không thể đưa bài vào hàng đợi AI."),
      );
    } finally {
      setWorking(false);
    }
  };

  const start = async (essay: CourseEssay) => {
    try {
      const response = await learningApi.startCourseEssay(courseId, essay.id);
      finishedAttemptRef.current = null;
      autoSubmittingRef.current = false;
      setActive({
        attemptId: response.data.attemptId,
        expiresAt: response.data.expiresAt,
        essay: response.data.essay,
      });
      setStudentAnswers({});
    } catch (error) {
      toast.error(
        getLearningErrorMessage(error, "Không thể bắt đầu bài tự luận."),
      );
    }
  };

  const submit = async (auto = false) => {
    if (!active || submittingRef.current) return;
    if (!auto &&
      active.essay.questions.some(
        (question) => !studentAnswersRef.current[question.id]?.trim(),
      )
    ) {
      toast.error("Bạn cần trả lời tất cả câu hỏi trước khi nộp.");
      return;
    }
    submittingRef.current = true;
    autoSubmittingRef.current = true;
    setWorking(true);
    try {
      await learningApi.submitCourseEssay(
        courseId,
        active.essay.id,
        active.attemptId,
        active.essay.questions.map((question) => ({
          questionId: question.id,
          text: studentAnswersRef.current[question.id]?.trim()
            || "Không trả lời (hết giờ).",
        })),
      );
      finishedAttemptRef.current = active.attemptId;
      setActive(null);
      toast.success(auto
        ? "Đã hết giờ. Hệ thống đã tự động nộp bài."
        : "Đã nộp bài. Giáo viên sẽ quyết định thời điểm gửi bài cho AI chấm.");
      await load();
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể nộp bài."));
    } finally {
      submittingRef.current = false;
      setWorking(false);
    }
  };

  const cancelActive = async () => {
    if (!active || working) return;
    setWorking(true);
    try {
      await learningApi.cancelCourseEssayAttempt(
        courseId, active.essay.id, active.attemptId,
      );
      finishedAttemptRef.current = active.attemptId;
      setActive(null);
      toast.info("Bài làm đã bị hủy và lượt làm đã được ghi nhận.");
      await load();
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể hủy bài làm."));
    } finally {
      setWorking(false);
    }
  };

  useEffect(() => {
    if (!active) return;
    const tick = () => {
      const seconds = Math.max(
        0,
        Math.ceil((new Date(active.expiresAt).getTime() - Date.now()) / 1000),
      );
      setRemainingSeconds(seconds);
      if (seconds === 0 && !autoSubmittingRef.current) {
        autoSubmittingRef.current = true;
        void submit(true);
      }
    };
    tick();
    const timer = window.setInterval(tick, 1000);
    return () => window.clearInterval(timer);
  }, [active?.attemptId]);

  useEffect(() => {
    if (!active) return;
    const attemptId = active.attemptId;
    const essayId = active.essay.id;
    const cancelOnExit = () => {
      if (finishedAttemptRef.current !== attemptId) {
        void learningApi.cancelCourseEssayAttempt(courseId, essayId, attemptId);
      }
    };
    window.addEventListener("beforeunload", cancelOnExit);
    return () => {
      window.removeEventListener("beforeunload", cancelOnExit);
      cancelOnExit();
    };
  }, [active?.attemptId, courseId]);

  const resetEssayAttempt = async (item: EssayRosterItem) => {
    if (!submissionsFor || !item.attemptId) return;
    setWorking(true);
    try {
      await learningApi.resetCourseEssayAttempt(
        courseId, submissionsFor.id, item.attemptId,
      );
      setSelectedAttempts((current) => {
        const next = new Set(current);
        next.delete(item.attemptId as number);
        return next;
      });
      toast.success(`Đã cho ${item.studentName} làm lại. Bài và điểm cũ đã được vô hiệu hóa.`);
      await refreshSubmissionWorkspace(submissionsFor);
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể mở lượt làm lại."));
    } finally {
      setWorking(false);
    }
  };

  const updateReviewCriterion = (
    answerId: number,
    gradeId: number,
    field:
      | "finalScore"
      | "finalReason"
      | "finalEvidence"
      | "finalImprovement"
      | "teacherNote",
    value: string | number,
  ) =>
    setReviewing((current) =>
      current
        ? {
            ...current,
            answers: current.answers.map((answer) =>
              answer.answerId !== answerId || !answer.grading
                ? answer
                : {
                    ...answer,
                    grading: {
                      ...answer.grading,
                      criteria: answer.grading.criteria.map((grade) =>
                        grade.id === gradeId
                          ? { ...grade, [field]: value }
                          : grade,
                      ),
                    },
                  },
            ),
          }
        : current,
    );

  const updateOverallFeedback = (answerId: number, value: string) =>
    setReviewing((current) =>
      current
        ? {
            ...current,
            answers: current.answers.map((answer) =>
              answer.answerId !== answerId || !answer.grading
                ? answer
                : {
                    ...answer,
                    grading: {
                      ...answer.grading,
                      finalOverallFeedback: value,
                    },
                  },
            ),
          }
        : current,
    );

  const replaceSubmission = (updated: EssaySubmission) => {
    setReviewing(updated);
    setSubmissions((current) =>
      current.map((item) =>
        item.attemptId === updated.attemptId ? updated : item,
      ),
    );
  };

  const startManualGrading = async (submission: EssaySubmission) => {
    setWorking(true);
    try {
      const response = await learningApi.startManualCourseEssayGrading(
        courseId,
        submission.essayId,
        submission.attemptId,
      );
      replaceSubmission(
        JSON.parse(JSON.stringify(response.data)) as EssaySubmission,
      );
      if (submissionsFor) {
        await refreshSubmissionWorkspace(submissionsFor);
      }
      toast.success(
        "Đã mở chế độ chấm thủ công. Bài này không được gửi cho AI.",
      );
    } catch (error) {
      toast.error(
        getLearningErrorMessage(error, "Không thể bắt đầu chấm thủ công."),
      );
    } finally {
      setWorking(false);
    }
  };

  const saveReview = async () => {
    if (!reviewing) return;
    const gradedAnswers = reviewing.answers.filter((answer) => answer.grading);
    if (
      !gradedAnswers.length ||
      gradedAnswers.some(
        (answer) =>
          !answer.grading!.finalOverallFeedback.trim() ||
          answer.grading!.criteria.some(
            (grade) =>
              !grade.finalReason.trim() ||
              grade.finalScore < 0 ||
              grade.finalScore > grade.maxPoints,
          ),
      )
    ) {
      toast.error("Điểm phải nằm trong giới hạn và lý do chấm không được trống.");
      return;
    }
    setWorking(true);
    try {
      const response = await learningApi.updateCourseEssayGrading(
        courseId,
        reviewing.essayId,
        reviewing.attemptId,
        {
          answers: gradedAnswers.map((answer) => ({
            gradingResultId: answer.grading!.id,
            finalOverallFeedback: answer.grading!.finalOverallFeedback,
            revisionNote: "Teacher adjusted selected AI grading fields.",
            criteria: answer.grading!.criteria.map((grade) => ({
              criterionGradeId: grade.id,
              finalScore: Number(grade.finalScore),
              finalReason: grade.finalReason,
              finalEvidence: grade.finalEvidence || undefined,
              finalImprovement: grade.finalImprovement || undefined,
              teacherNote: grade.teacherNote || undefined,
            })),
          })),
        },
      );
      replaceSubmission(response.data);
      toast.success(
        "Đã lưu phần chỉnh sửa. Bản chấm gốc của AI vẫn được giữ nguyên.",
      );
    } catch (error) {
      toast.error(
        getLearningErrorMessage(error, "Không thể lưu phần chấm đã sửa."),
      );
    } finally {
      setWorking(false);
    }
  };

  const reopenGrading = async (submission: EssaySubmission) => {
    if (
      !window.confirm(
        "Mở chấm lại sẽ tạm ẩn điểm đã công bố khỏi học sinh cho đến khi bạn duyệt và công bố điểm mới. Tiếp tục?",
      )
    ) {
      return;
    }
    setWorking(true);
    try {
      const response = await learningApi.reopenCourseEssayGrading(
        courseId,
        submission.essayId,
        submission.attemptId,
      );
      replaceSubmission(
        JSON.parse(JSON.stringify(response.data)) as EssaySubmission,
      );
      if (submissionsFor) {
        await refreshSubmissionWorkspace(submissionsFor);
      }
      toast.success(
        "Đã mở chấm lại. Hãy sửa điểm, lưu, duyệt và công bố để học sinh nhận điểm mới.",
      );
    } catch (error) {
      toast.error(
        getLearningErrorMessage(error, "Không thể mở chấm lại bài tự luận."),
      );
    } finally {
      setWorking(false);
    }
  };

  const approve = async () => {
    if (!reviewing) return;
    setWorking(true);
    try {
      const response = await learningApi.approveCourseEssayGrading(
        courseId,
        reviewing.essayId,
        reviewing.attemptId,
      );
      replaceSubmission(response.data);
      toast.success("Đã duyệt điểm. Học sinh vẫn chưa thấy cho đến khi công bố.");
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể duyệt điểm."));
    } finally {
      setWorking(false);
    }
  };

  const release = async () => {
    if (!reviewing) return;
    setWorking(true);
    try {
      const response = await learningApi.releaseCourseEssayGrading(
        courseId,
        reviewing.essayId,
        reviewing.attemptId,
      );
      replaceSubmission(response.data);
      toast.success(
        "Đã công bố điểm và cập nhật năng lực kỹ năng của học sinh.",
      );
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể công bố điểm."));
    } finally {
      setWorking(false);
    }
  };

  return (
    <div className="space-y-5">
      <section className="rounded-[1.75rem] border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <p className="text-sm font-bold text-violet-600">
              Chấm tự luận minh bạch
            </p>
            <h2 className="mt-1 text-xl font-black">Bài kiểm tra tự luận</h2>
            <p className="mt-2 max-w-2xl text-sm text-slate-500">
              AI chấm nháp theo rubric. Giáo viên có thể sửa riêng từng điểm,
              lý do hoặc phản hồi trước khi duyệt và công bố.
            </p>
          </div>
          {isTeacher && !embedded && (
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={() => openEditor("AI")}
                className="inline-flex items-center gap-2 rounded-xl border border-violet-200 px-4 py-2.5 text-sm font-bold text-violet-700"
              >
                <Sparkles className="h-4 w-4" /> Tạo bằng AI
              </button>
              <button
                type="button"
                onClick={() => openEditor("MANUAL")}
                className="inline-flex items-center gap-2 rounded-xl bg-violet-600 px-4 py-2.5 text-sm font-bold text-white"
              >
                <Plus className="h-4 w-4" /> Tạo thủ công
              </button>
            </div>
          )}
        </div>

        {isTeacher && !embedded && (
          <div className="mt-5 rounded-2xl bg-slate-50 p-4 dark:bg-slate-800/60">
            <div className="grid gap-3 lg:grid-cols-[1fr_190px_auto]">
              <label className="relative">
                <Search className="absolute left-3 top-3 h-4 w-4 text-slate-400" />
                <input
                  value={searchStudent}
                  onChange={(event) => setSearchStudent(event.target.value)}
                  placeholder="Tất cả học sinh hoặc tìm theo tên"
                  className="w-full rounded-xl border border-slate-200 bg-white py-2.5 pl-9 pr-3 text-sm"
                />
              </label>
              <select
                value={dateFilter}
                onChange={(event) =>
                  setDateFilter(event.target.value as DateFilter)
                }
                className="rounded-xl border border-slate-200 bg-white px-3 py-2.5 text-sm"
              >
                <option value="ALL">Tất cả thời gian</option>
                <option value="TODAY">Hôm nay</option>
                <option value="WEEK">Tuần này</option>
                <option value="MONTH">Tháng này</option>
                <option value="CUSTOM">Tùy chọn</option>
              </select>
              <span className="flex items-center gap-2 text-xs font-bold text-slate-500">
                <CalendarDays className="h-4 w-4" /> Lọc tự luận
              </span>
            </div>
            {dateFilter === "CUSTOM" && (
              <div className="mt-3 grid gap-3 sm:grid-cols-2">
                <input type="date" value={customFrom} onChange={(event) => setCustomFrom(event.target.value)} className="rounded-xl border p-2.5 text-sm" />
                <input type="date" value={customTo} onChange={(event) => setCustomTo(event.target.value)} className="rounded-xl border p-2.5 text-sm" />
              </div>
            )}
          </div>
        )}

        <div
          className={`mt-6 grid gap-4 ${
            splitView
              ? "max-h-[calc(100vh-15rem)] grid-cols-1 overflow-y-auto pr-2"
              : "lg:grid-cols-2"
          }`}
        >
          {!essays.length && (
            <div className="col-span-full rounded-2xl bg-slate-50 py-12 text-center dark:bg-slate-800/50">
              <FilePenLine className="mx-auto h-10 w-10 text-slate-300" />
              <p className="mt-3 font-bold">Chưa có bài tự luận</p>
            </div>
          )}
          {essays
            .filter((essay) => !onlyAssessmentId || essay.id === onlyAssessmentId)
            .filter((essay) => {
              const searchValue = normalizeSearch(searchStudent);
              const identity = (
                essay.assignedStudentName || "Tất cả học sinh"
              ).toLocaleLowerCase("vi");
              return (
                (!searchValue || identity.includes(searchValue)) &&
                matchesCreatedDate(
                  essay.createdAt,
                  dateFilter,
                  customFrom,
                  customTo,
                )
              );
            })
            .map((essay) => (
            <article
              key={essay.id}
              className="rounded-2xl border border-slate-200 p-5 dark:border-slate-800"
            >
              <div className="flex items-start justify-between gap-3">
                <div>
                  <h3 className="font-black">{essay.title}</h3>
                  <p className="mt-1 text-xs text-slate-500">
                    {essay.questionCount} câu · {essay.durationMinutes} phút ·
                    đạt từ {essay.passingScore}%
                  </p>
                  <p className="mt-1 text-xs text-slate-400">
                    Tạo lúc {new Date(essay.createdAt).toLocaleString("vi-VN")}
                  </p>
                  {isTeacher && (
                    <p className="mt-1 text-xs font-bold text-violet-600">
                      Giao cho: {essay.assignedStudentName || "Tất cả học sinh"}
                    </p>
                  )}
                </div>
                <span
                  className={`rounded-full px-3 py-1 text-xs font-bold ${
                    essay.status === "PUBLISHED"
                      ? "bg-emerald-50 text-emerald-700"
                      : "bg-amber-50 text-amber-700"
                  }`}
                >
                  {essay.status}
                </span>
              </div>
              <div className="mt-4 flex flex-wrap gap-2">
                {isTeacher ? (
                  <>
                    {essay.status === "DRAFT" && !essay.learningPathId && (
                      <button
                        type="button"
                        disabled={working}
                        onClick={() => void publish(essay)}
                        className="inline-flex items-center gap-2 rounded-xl bg-blue-600 px-3 py-2 text-xs font-bold text-white disabled:opacity-50"
                      >
                        <Send className="h-4 w-4" /> Phát hành
                      </button>
                    )}
                    {essay.status === "DRAFT" && (
                      <button
                        type="button"
                        disabled={working}
                        onClick={() => openEssayEditor(essay)}
                        className="rounded-xl border border-blue-200 px-3 py-2 text-xs font-bold text-blue-700"
                      >
                        Chỉnh sửa
                      </button>
                    )}
                    {essay.status === "DRAFT" && !essay.learningPathId && (
                      <button
                        type="button"
                        disabled={working}
                        onClick={() => void deleteEssay(essay)}
                        className="inline-flex items-center gap-2 rounded-xl border border-rose-200 px-3 py-2 text-xs font-bold text-rose-700 disabled:opacity-50"
                      >
                        <Trash2 className="h-4 w-4" /> Xóa
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => void openSubmissions(essay)}
                      className="inline-flex items-center gap-2 rounded-xl bg-slate-100 px-3 py-2 text-xs font-bold text-slate-700 dark:bg-slate-800 dark:text-slate-200"
                    >
                      <ClipboardCheck className="h-4 w-4" /> Xem bài nộp
                    </button>
                  </>
                ) : (
                  <button
                    type="button"
                    disabled={
                      working
                      || history.some((submission) => submission.essayId === essay.id)
                    }
                    onClick={() => void start(essay)}
                    className="inline-flex items-center gap-2 rounded-xl bg-violet-600 px-4 py-2 text-xs font-bold text-white disabled:cursor-not-allowed disabled:bg-slate-300"
                  >
                    <FilePenLine className="h-4 w-4" />
                    {history.some((submission) => submission.essayId === essay.id)
                      ? "Đã dùng lượt"
                      : "Làm bài"}
                  </button>
                )}
                <span className="inline-flex items-center gap-1 px-2 py-2 text-xs font-semibold text-slate-500">
                  <Eye className="h-3.5 w-3.5" />
                  {essay.reviewEnabled
                    ? "Cho xem rubric sau công bố"
                    : "Chỉ hiện điểm"}
                </span>
              </div>
            </article>
          ))}
        </div>
      </section>

      {isTeacher && submissionsFor && (
        <section className="rounded-[1.75rem] border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <p className="text-sm font-bold text-blue-600">
                Tiến độ và hàng đợi AI
              </p>
              <h2 className="text-xl font-black">{submissionsFor.title}</h2>
            </div>
            <div className="flex gap-2">
              <button
                type="button"
                onClick={() =>
                  void refreshSubmissionWorkspace(submissionsFor)
                }
                className="rounded-xl bg-slate-100 p-2 dark:bg-slate-800"
                title="Làm mới"
              >
                <RefreshCw className="h-5 w-5" />
              </button>
              <button
                type="button"
                onClick={() => setSubmissionsFor(null)}
                className="rounded-xl p-2 hover:bg-slate-100 dark:hover:bg-slate-800"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
          </div>

          <div className="mt-5 flex flex-wrap items-center justify-between gap-3 rounded-2xl bg-violet-50 p-4 dark:bg-violet-950/20">
            <div>
              <p className="font-black">
                Đã chọn {selectedAttempts.size} bài
              </p>
              <p className="mt-1 text-xs text-slate-500">
                Mỗi học sinh là một job; toàn bộ bài được gửi trong một request
                Gemini.
              </p>
            </div>
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={() =>
                  setSelectedAttempts(
                    new Set(
                      roster
                        .filter((item) => item.canQueue && item.attemptId)
                        .map((item) => item.attemptId as number),
                    ),
                  )
                }
                className="rounded-xl bg-white px-3 py-2 text-xs font-bold text-violet-700 shadow-sm dark:bg-slate-900"
              >
                Chọn tất cả bài có thể chấm
              </button>
              <button
                type="button"
                disabled={working || !selectedAttempts.size}
                onClick={() => void queueSelected()}
                className="inline-flex items-center gap-2 rounded-xl bg-violet-600 px-4 py-2 text-xs font-bold text-white disabled:opacity-50"
              >
                <Bot className="h-4 w-4" />
                Gửi {selectedAttempts.size || ""} bài vào hàng đợi AI
              </button>
            </div>
          </div>

          {!roster.length ? (
            <p className="mt-5 rounded-2xl bg-slate-50 py-10 text-center text-sm text-slate-500 dark:bg-slate-800/50">
              Khóa học chưa có học sinh.
            </p>
          ) : (
            <div className="mt-5 overflow-x-auto">
              <table className="w-full min-w-[900px] text-left text-sm">
                <thead className="text-xs uppercase text-slate-500">
                  <tr>
                    <th className="pb-3 pr-3">Chọn</th>
                    <th className="pb-3">Học sinh</th>
                    <th className="pb-3">Nộp lúc</th>
                    <th className="pb-3">Trạng thái</th>
                    <th className="pb-3">Điểm</th>
                    <th className="pb-3" />
                  </tr>
                </thead>
                <tbody>
                  {roster.map((item) => {
                    const submission = item.attemptId
                      ? submissions.find(
                          (candidate) =>
                            candidate.attemptId === item.attemptId,
                        )
                      : undefined;
                    return (
                      <tr
                        key={item.studentId}
                        className="border-t border-slate-100 dark:border-slate-800"
                      >
                        <td className="py-3 pr-3">
                          <input
                            type="checkbox"
                            disabled={!item.canQueue || !item.attemptId}
                            checked={
                              !!item.attemptId &&
                              selectedAttempts.has(item.attemptId)
                            }
                            onChange={() =>
                              item.attemptId && toggleAttempt(item.attemptId)
                            }
                            className="h-4 w-4"
                          />
                        </td>
                        <td className="py-3">
                          <p className="font-bold">{item.studentName}</p>
                          <p className="text-xs text-slate-500">
                            {item.studentEmail}
                          </p>
                        </td>
                        <td className="py-3 text-slate-500">
                          {item.submittedAt
                            ? new Date(item.submittedAt).toLocaleString()
                            : "—"}
                        </td>
                        <td>
                          <span
                            className={`rounded-full px-2.5 py-1 text-xs font-bold ${statusStyle(
                              item.status,
                            )}`}
                          >
                            {statusLabel(item.status)}
                          </span>
                          {item.aiError && (
                            <p
                              className="mt-1 max-w-xs truncate text-xs text-rose-600"
                              title={item.aiError}
                            >
                              {item.aiError}
                            </p>
                          )}
                        </td>
                        <td className="font-black">
                          {item.score == null
                            ? "—"
                            : `${item.score}/${item.maxScore}`}
                        </td>
                        <td className="text-right">
                          <div className="flex justify-end gap-2">
                            {item.attemptId && item.status !== "AI_GRADING" && (
                              <button
                                type="button"
                                disabled={working}
                                onClick={() => void resetEssayAttempt(item)}
                                className="rounded-xl bg-amber-500 px-3 py-2 text-xs font-bold text-white disabled:opacity-50"
                              >
                                Cho làm lại
                              </button>
                            )}
                            {submission && item.status === "SUBMITTED" && (
                              <button
                                type="button"
                                disabled={working}
                                onClick={() =>
                                  void startManualGrading(submission)
                                }
                                className="rounded-xl bg-emerald-600 px-3 py-2 text-xs font-bold text-white disabled:opacity-50"
                              >
                                Chấm thủ công
                              </button>
                            )}
                            {submission && item.status === "RELEASED" && (
                              <button
                                type="button"
                                disabled={working}
                                onClick={() => void reopenGrading(submission)}
                                className="rounded-xl bg-violet-600 px-3 py-2 text-xs font-bold text-white disabled:opacity-50"
                              >
                                Chấm lại điểm
                              </button>
                            )}
                            {submission &&
                              item.status !== "AI_QUEUED" &&
                              item.status !== "AI_GRADING" && (
                              <button
                                type="button"
                                onClick={() =>
                                  setReviewing(
                                    JSON.parse(
                                      JSON.stringify(submission),
                                    ) as EssaySubmission,
                                  )
                                }
                                className="rounded-xl bg-blue-600 px-3 py-2 text-xs font-bold text-white"
                              >
                                {submission.answers.some(
                                  (answer) => answer.grading,
                                )
                                  ? "Chấm và duyệt"
                                  : "Xem bài"}
                              </button>
                            )}
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}

      {!isTeacher && history.length > 0 && (
        <section className="rounded-[1.75rem] border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
          <h2 className="text-xl font-black">Bài đã nộp</h2>
          <div className="mt-5 space-y-3">
            {history.map((submission) => (
              <article
                key={submission.attemptId}
                className="rounded-2xl border border-slate-200 p-4 dark:border-slate-800"
              >
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div>
                    <h3 className="font-bold">{submission.essayTitle}</h3>
                    <p className="mt-1 text-xs text-slate-500">
                      {submission.submittedAt
                        ? new Date(submission.submittedAt).toLocaleString()
                        : "Đang làm"}
                    </p>
                  </div>
                  <div className="text-right">
                    <span
                      className={`rounded-full px-2.5 py-1 text-xs font-bold ${statusStyle(
                        submission.status,
                      )}`}
                    >
                      {submission.status}
                    </span>
                    <p className="mt-2 font-black">
                      {submission.released
                        ? `${submission.percentage?.toFixed(1)}%`
                        : submission.status === "SUBMITTED"
                          ? "Đã nộp · Chờ Teacher gửi AI"
                          : submission.status === "AI_QUEUED"
                            ? "Đang chờ AI"
                            : submission.status === "AI_GRADING"
                              ? "AI đang chấm"
                              : "Chờ giáo viên duyệt"}
                    </p>
                  </div>
                </div>
                {submission.reviewAllowed && (
                  <button
                    type="button"
                    onClick={() => setReviewing(submission)}
                    className="mt-3 inline-flex items-center gap-2 rounded-xl bg-slate-100 px-3 py-2 text-xs font-bold dark:bg-slate-800"
                  >
                    <Eye className="h-4 w-4" /> Xem nhận xét và rubric
                  </button>
                )}
              </article>
            ))}
          </div>
        </section>
      )}

      {editor && (
        <div className="fixed inset-0 z-[10000] overflow-y-auto bg-slate-950/60 p-4 backdrop-blur-sm">
          <div className="mx-auto my-8 max-w-5xl rounded-[2rem] bg-slate-50 p-6 shadow-2xl dark:bg-slate-950 md:p-8">
            <div className="flex items-start justify-between gap-4">
              <div>
                <p className="text-sm font-bold text-violet-600">
                  {creationMethod === "AI" ? "AI tạo bản nháp" : "Rubric nhất quán"}
                </p>
                <h2 className="mt-1 text-2xl font-black">Tạo bài tự luận</h2>
              </div>
              <button type="button" onClick={() => setEditor(false)}>
                <X />
              </button>
            </div>
            <div className="mt-5 flex rounded-xl bg-slate-200 p-1 dark:bg-slate-800">
              <button
                type="button"
                onClick={() => setCreationMethod("MANUAL")}
                className={`flex-1 rounded-lg px-3 py-2 text-sm font-bold ${creationMethod === "MANUAL" ? "bg-white shadow-sm dark:bg-slate-900" : "text-slate-500"}`}
              >
                Tạo thủ công
              </button>
              <button
                type="button"
                onClick={() => setCreationMethod("AI")}
                className={`flex-1 rounded-lg px-3 py-2 text-sm font-bold ${creationMethod === "AI" ? "bg-white text-violet-700 shadow-sm dark:bg-slate-900" : "text-slate-500"}`}
              >
                AI hỗ trợ
              </button>
            </div>

            {creationMethod === "AI" && (
              <section className="mt-5 rounded-2xl border border-violet-200 bg-violet-50/70 p-5 dark:border-violet-900 dark:bg-violet-950/20">
                <div className="flex items-start gap-3">
                  <Sparkles className="mt-0.5 h-5 w-5 text-violet-600" />
                  <div>
                    <h3 className="font-black">Nguồn và cách AI hỗ trợ</h3>
                    <p className="mt-1 text-xs leading-5 text-slate-500">
                      Bạn có thể để trống toàn bộ hoặc nhập trước câu hỏi, đáp án,
                      rubric ở form bên dưới rồi yêu cầu AI bổ sung.
                    </p>
                  </div>
                </div>
                <div className="mt-4 grid gap-3 md:grid-cols-2">
                  <label className="text-sm font-bold">
                    Phạm vi kiến thức
                    <select
                      value={scopeType}
                      onChange={(event) => {
                        const value = event.target.value as typeof scopeType;
                        setScopeType(value);
                        setScopeId(
                          value === "LESSON"
                            ? modules.flatMap((module) => module.lessons)[0]?.id
                            : value === "MODULE"
                              ? modules[0]?.id
                              : undefined,
                        );
                      }}
                      className={`${fieldClass} mt-1`}
                    >
                      <option value="LESSON">Một Lesson</option>
                      <option value="MODULE">Một Module</option>
                      <option value="COURSE">Toàn bộ Course</option>
                    </select>
                  </label>
                  {scopeType === "LESSON" && (
                    <label className="text-sm font-bold">
                      Chọn Lesson
                      <select
                        value={scopeId || ""}
                        onChange={(event) => setScopeId(Number(event.target.value))}
                        className={`${fieldClass} mt-1`}
                      >
                        {modules.flatMap((module) =>
                          module.lessons.map((lesson) => (
                            <option key={lesson.id} value={lesson.id}>
                              {module.title} · {lesson.title}
                            </option>
                          )))}
                      </select>
                    </label>
                  )}
                  {scopeType === "MODULE" && (
                    <label className="text-sm font-bold">
                      Chọn Module
                      <select
                        value={scopeId || ""}
                        onChange={(event) => setScopeId(Number(event.target.value))}
                        className={`${fieldClass} mt-1`}
                      >
                        {modules.map((module) => (
                          <option key={module.id} value={module.id}>
                            {module.title}
                          </option>
                        ))}
                      </select>
                    </label>
                  )}
                  <label className="text-sm font-bold">
                    Chế độ AI
                    <select
                      value={aiMode}
                      onChange={(event) => setAiMode(event.target.value as EssayAiMode)}
                      className={`${fieldClass} mt-1`}
                    >
                      <option value="PRESERVE_AND_FILL">
                        Giữ nguyên và bổ sung phần thiếu
                      </option>
                      <option value="IMPROVE_AND_COMPLETE">
                        Cải thiện và hoàn chỉnh
                      </option>
                    </select>
                  </label>
                  <div className="grid grid-cols-2 gap-3">
                    <label className="text-sm font-bold">
                      Số câu
                      <input
                        type="number"
                        min={1}
                        max={20}
                        value={aiQuestionCount}
                        onChange={(event) =>
                          setAiQuestionCount(Number(event.target.value))}
                        className={`${fieldClass} mt-1`}
                      />
                    </label>
                    <label className="text-sm font-bold">
                      Độ khó
                      <select
                        value={aiDifficulty}
                        onChange={(event) =>
                          setAiDifficulty(event.target.value as typeof aiDifficulty)}
                        className={`${fieldClass} mt-1`}
                      >
                        <option value="EASY">Dễ</option>
                        <option value="MEDIUM">Trung bình</option>
                        <option value="HARD">Khó</option>
                      </select>
                    </label>
                  </div>
                </div>
                <div className="mt-4 rounded-xl bg-white p-3 text-xs leading-5 text-slate-600 dark:bg-slate-900">
                  {aiMode === "PRESERVE_AND_FILL"
                    ? "AI giữ nguyên các trường bạn đã nhập và chỉ hoàn thiện phần còn thiếu."
                    : "AI dùng nội dung bạn nhập làm ý định gốc và được phép viết lại rõ ràng, đầy đủ hơn."}
                </div>
                <button
                  type="button"
                  disabled={working}
                  onClick={() => void generateEssayDraft()}
                  className="mt-4 inline-flex w-full items-center justify-center gap-2 rounded-xl bg-violet-600 px-5 py-3 font-bold text-white disabled:opacity-50"
                >
                  <Sparkles className="h-4 w-4" />
                  {working ? "AI đang tạo bản nháp..." : "AI tạo / hoàn thiện đề"}
                </button>
              </section>
            )}
            <div className="mt-6 grid gap-4 md:grid-cols-4">
              <label className="md:col-span-2">
                <span className="mb-2 block text-sm font-bold">Tên bài</span>
                <input
                  value={title}
                  onChange={(event) => setTitle(event.target.value)}
                  className={fieldClass}
                />
              </label>
              <label>
                <span className="mb-2 block text-sm font-bold">Thời gian</span>
                <input
                  type="number"
                  min={1}
                  max={480}
                  value={duration}
                  onChange={(event) => setDuration(Number(event.target.value))}
                  className={fieldClass}
                />
              </label>
              <label>
                <span className="mb-2 block text-sm font-bold">Điểm đạt (%)</span>
                <input
                  type="number"
                  min={0}
                  max={100}
                  value={passing}
                  onChange={(event) => setPassing(Number(event.target.value))}
                  className={fieldClass}
                />
              </label>
            </div>
            <label className="mt-4 flex items-center gap-3 rounded-xl bg-white p-4 text-sm font-bold shadow-sm dark:bg-slate-900">
              <input
                type="checkbox"
                checked={reviewEnabled}
                onChange={(event) => setReviewEnabled(event.target.checked)}
              />
              Sau khi công bố, cho học sinh xem đáp án tham khảo, rubric và
              phản hồi chi tiết
            </label>
            <div className="mt-5 space-y-5">
              {questions.map((question, questionIndex) => (
                <section
                  key={questionIndex}
                  className="rounded-2xl bg-white p-5 shadow-sm dark:bg-slate-900"
                >
                  <div className="flex items-center justify-between">
                    <h3 className="font-black">Câu {questionIndex + 1}</h3>
                    {questions.length > 1 && (
                      <button
                        type="button"
                        onClick={() =>
                          setQuestions((current) =>
                            current.filter((_, index) => index !== questionIndex),
                          )
                        }
                        className="text-xs font-bold text-rose-600"
                      >
                        Xóa câu
                      </button>
                    )}
                  </div>
                  <label className="mt-4 block">
                    <span className="mb-2 block text-sm font-bold">Đề bài</span>
                    <textarea
                      rows={3}
                      value={question.text}
                      onChange={(event) =>
                        updateQuestion(questionIndex, {
                          text: event.target.value,
                        })
                      }
                      className={fieldClass}
                    />
                  </label>
                  <label className="mt-4 block">
                    <span className="mb-2 block text-sm font-bold">
                      Đáp án tham khảo
                    </span>
                    <textarea
                      rows={4}
                      value={question.referenceAnswer}
                      onChange={(event) =>
                        updateQuestion(questionIndex, {
                          referenceAnswer: event.target.value,
                        })
                      }
                      className={fieldClass}
                    />
                  </label>
                  <div className="mt-5 space-y-3">
                    <div className="flex items-center justify-between">
                      <h4 className="text-sm font-black">Tiêu chí rubric</h4>
                      <button
                        type="button"
                        onClick={() =>
                          updateQuestion(questionIndex, {
                            criteria: [
                              ...question.criteria,
                              blankCriterion(skills[0]?.id),
                            ],
                          })
                        }
                        className="text-xs font-bold text-blue-600"
                      >
                        + Thêm tiêu chí
                      </button>
                    </div>
                    {question.criteria.map((criterion, criterionIndex) => (
                      <div
                        key={criterionIndex}
                        className="grid gap-3 rounded-xl border border-violet-100 bg-violet-50/50 p-4 dark:border-violet-900/40 dark:bg-violet-950/20 md:grid-cols-6"
                      >
                        <input
                          placeholder="Tên tiêu chí"
                          value={criterion.name}
                          onChange={(event) =>
                            updateCriterion(questionIndex, criterionIndex, {
                              name: event.target.value,
                            })
                          }
                          className={`${fieldClass} md:col-span-2`}
                        />
                        <select
                          value={criterion.skillId}
                          onChange={(event) =>
                            updateCriterion(questionIndex, criterionIndex, {
                              skillId: Number(event.target.value),
                            })
                          }
                          className={`${fieldClass} md:col-span-2`}
                        >
                          {skills.map((skill) => (
                            <option key={skill.id} value={skill.id}>
                              {skill.name}
                            </option>
                          ))}
                        </select>
                        <input
                          type="number"
                          min={1}
                          max={100}
                          value={criterion.maxPoints}
                          onChange={(event) =>
                            updateCriterion(questionIndex, criterionIndex, {
                              maxPoints: Number(event.target.value),
                            })
                          }
                          className={fieldClass}
                        />
                        <button
                          type="button"
                          disabled={question.criteria.length === 1}
                          onClick={() =>
                            updateQuestion(questionIndex, {
                              criteria: question.criteria.filter(
                                (_, index) => index !== criterionIndex,
                              ),
                            })
                          }
                          className="text-xs font-bold text-rose-600 disabled:opacity-30"
                        >
                          Xóa
                        </button>
                        <textarea
                          rows={2}
                          placeholder="Mô tả rõ điều kiện để đạt điểm tiêu chí này"
                          value={criterion.description}
                          onChange={(event) =>
                            updateCriterion(questionIndex, criterionIndex, {
                              description: event.target.value,
                            })
                          }
                          className={`${fieldClass} md:col-span-6`}
                        />
                      </div>
                    ))}
                  </div>
                </section>
              ))}
            </div>
            <div className="mt-5 flex flex-wrap justify-between gap-3">
              <button
                type="button"
                onClick={() =>
                  setQuestions((current) => [
                    ...current,
                    blankQuestion(skills[0]?.id),
                  ])
                }
                className="rounded-xl bg-slate-200 px-4 py-3 text-sm font-bold dark:bg-slate-800"
              >
                + Thêm câu hỏi
              </button>
              <button
                type="button"
                disabled={working}
                onClick={() => void createEssay()}
                className="rounded-xl bg-violet-600 px-6 py-3 text-sm font-bold text-white disabled:opacity-50"
              >
                {working ? "Đang lưu..." : "Lưu bản nháp"}
              </button>
            </div>
          </div>
        </div>
      )}

      {active && (
        <div className="fixed inset-0 z-[10000] overflow-y-auto bg-slate-950/60 p-4 backdrop-blur-sm">
          <div className="mx-auto my-8 max-w-4xl rounded-[2rem] bg-white p-6 shadow-2xl dark:bg-slate-950 md:p-8">
            <div className="flex items-start justify-between gap-4">
              <div>
                <p className={`inline-flex items-center gap-2 text-sm font-black ${remainingSeconds <= 60 ? "text-rose-600" : "text-violet-600"}`}>
                  <Clock3 className="h-4 w-4" /> Còn lại {formatRemaining(remainingSeconds)}
                </p>
                <h2 className="mt-1 text-2xl font-black">
                  {active.essay.title}
                </h2>
              </div>
              <button
                type="button"
                disabled={working}
                onClick={() => void cancelActive()}
                className="rounded-xl border px-3 py-2 text-sm font-bold text-rose-600 disabled:opacity-50"
                title="Thoát sẽ hủy bài và vẫn tính là đã dùng lượt"
              >
                Thoát và hủy
              </button>
            </div>
            <div className="mt-6 space-y-5">
              {active.essay.questions.map((question, index) => (
                <section
                  key={question.id}
                  className="rounded-2xl border border-slate-200 p-5 dark:border-slate-800"
                >
                  <h3 className="font-black">
                    Câu {index + 1} · {question.points} điểm
                  </h3>
                  <p className="mt-2 whitespace-pre-wrap text-sm leading-6">
                    {question.text}
                  </p>
                  <div className="mt-3 flex flex-wrap gap-2">
                    {question.criteria.map((criterion) => (
                      <span
                        key={criterion.id}
                        className="rounded-full bg-violet-50 px-3 py-1 text-xs font-bold text-violet-700"
                      >
                        {criterion.name}: {criterion.maxPoints}đ
                      </span>
                    ))}
                  </div>
                  <textarea
                    rows={9}
                    value={studentAnswers[question.id] || ""}
                    onChange={(event) =>
                      setStudentAnswers((current) => ({
                        ...current,
                        [question.id]: event.target.value,
                      }))
                    }
                    placeholder="Nhập bài làm của bạn..."
                    className={`${fieldClass} mt-4`}
                  />
                </section>
              ))}
            </div>
            <button
              type="button"
              disabled={working}
              onClick={() => void submit()}
              className="mt-5 w-full rounded-xl bg-violet-600 px-5 py-3 font-bold text-white disabled:opacity-50"
            >
              {working ? "Đang lưu bài..." : "Nộp bài"}
            </button>
          </div>
        </div>
      )}

      {reviewing && (
        <div
          className="fixed inset-0 z-[10000] overflow-y-auto bg-slate-950/60 p-4 backdrop-blur-sm"
          onClick={() => setReviewing(null)}
        >
          <div
            className="mx-auto my-8 max-w-6xl rounded-[2rem] bg-slate-50 p-6 shadow-2xl dark:bg-slate-950 md:p-8"
            onClick={(event) => event.stopPropagation()}
          >
            <div className="flex flex-wrap items-start justify-between gap-4">
              <div>
                <p className="text-sm font-bold text-violet-600">
                  {isTeacher
                    ? reviewing.answers.some(
                        (answer) =>
                          answer.grading?.status === "MANUAL_GRADING",
                      )
                      ? "Teacher chấm thủ công"
                      : "Duyệt bản chấm của AI"
                    : "Kết quả bài tự luận"}
                </p>
                <h2 className="mt-1 text-2xl font-black">
                  {reviewing.essayTitle}
                </h2>
                <p className="mt-1 text-sm text-slate-500">
                  {reviewing.studentName} · {reviewing.status}
                </p>
              </div>
              <button type="button" onClick={() => setReviewing(null)}>
                <X />
              </button>
            </div>

            <div className="mt-6 space-y-6">
              {reviewing.answers.map((answer, answerIndex) => (
                <section
                  key={answer.answerId}
                  className="rounded-2xl bg-white p-5 shadow-sm dark:bg-slate-900"
                >
                  <h3 className="font-black">
                    Câu {answerIndex + 1}: {answer.questionText}
                  </h3>
                  {answer.referenceAnswer && (
                    <div className="mt-4 rounded-xl bg-blue-50 p-4 text-sm dark:bg-blue-950/20">
                      <p className="font-bold text-blue-700">
                        Đáp án tham khảo
                      </p>
                      <p className="mt-1 whitespace-pre-wrap">
                        {answer.referenceAnswer}
                      </p>
                    </div>
                  )}
                  <div className="mt-4 rounded-xl bg-slate-50 p-4 text-sm dark:bg-slate-800/60">
                    <p className="font-bold">Bài làm của học sinh</p>
                    <p className="mt-1 whitespace-pre-wrap">
                      {answer.answerText}
                    </p>
                  </div>
                  {!answer.grading ? (
                    <p className="mt-4 text-sm text-slate-500">
                      Chi tiết chấm không được công khai.
                    </p>
                  ) : (
                    <>
                      {isTeacher &&
                        answer.grading.promptInjectionDetected && (
                          <div className="mt-4 rounded-2xl border border-amber-300 bg-amber-50 p-4 text-amber-900 dark:border-amber-800 dark:bg-amber-950/30 dark:text-amber-200">
                            <p className="flex items-center gap-2 font-black">
                              <AlertTriangle className="h-5 w-5" />
                              Cảnh báo prompt injection · mức{" "}
                              {answer.grading.promptInjectionRiskLevel}
                            </p>
                            <p className="mt-2 text-sm">
                              Bài làm có câu chữ hướng dẫn hoặc thao túng AI.
                              Hệ thống đã bỏ qua các chỉ thị này và bài bắt buộc
                              được giáo viên kiểm tra trước khi phát hành.
                            </p>
                            {answer.grading.promptInjectionSignals.length > 0 && (
                              <div className="mt-3 flex flex-wrap gap-2">
                                {answer.grading.promptInjectionSignals.map(
                                  (signal) => (
                                    <span
                                      key={signal}
                                      className="rounded-full bg-amber-200/70 px-2.5 py-1 text-xs font-bold dark:bg-amber-900/60"
                                    >
                                      {signal}
                                    </span>
                                  ),
                                )}
                              </div>
                            )}
                          </div>
                        )}
                      {answer.grading.errorMessage && (
                        <p className="mt-4 rounded-xl bg-rose-50 p-3 text-sm font-semibold text-rose-700">
                          AI chấm lỗi: {answer.grading.errorMessage}. Giáo viên
                          có thể chấm thủ công ngay tại đây.
                        </p>
                      )}
                      <div className="mt-4 space-y-4">
                        {answer.grading.criteria.map((grade) => (
                          <div
                            key={grade.id}
                            className="overflow-hidden rounded-2xl border border-slate-200 dark:border-slate-800"
                          >
                            <div className="flex flex-wrap items-center justify-between gap-3 bg-slate-50 px-4 py-3 dark:bg-slate-800/60">
                              <div>
                                <p className="font-black">
                                  {grade.criterionName}
                                </p>
                                <p className="text-xs text-slate-500">
                                  Skill: {grade.skillName} · tối đa{" "}
                                  {grade.maxPoints} điểm
                                </p>
                              </div>
                              {grade.edited && (
                                <span className="rounded-full bg-amber-100 px-2.5 py-1 text-xs font-bold text-amber-700">
                                  Teacher đã chỉnh
                                </span>
                              )}
                            </div>
                            <div className="grid gap-0 md:grid-cols-2">
                              <div className="border-b border-slate-200 p-4 dark:border-slate-800 md:border-b-0 md:border-r">
                                {answer.grading!.status ===
                                "MANUAL_GRADING" ? (
                                  <>
                                    <p className="inline-flex items-center gap-2 text-sm font-black text-emerald-700">
                                      <FilePenLine className="h-4 w-4" />
                                      Chế độ chấm thủ công
                                    </p>
                                    <p className="mt-3 text-sm leading-6 text-slate-500">
                                      Bài này chưa được gửi cho AI. Teacher nhập
                                      điểm, lý do và góp ý trực tiếp ở cột bên
                                      phải.
                                    </p>
                                  </>
                                ) : (
                                  <>
                                    <p className="inline-flex items-center gap-2 text-sm font-black text-violet-700">
                                      <Bot className="h-4 w-4" /> Bản chấm gốc
                                      AI
                                    </p>
                                    <p className="mt-3 text-2xl font-black">
                                      {grade.aiScore}/{grade.maxPoints}
                                    </p>
                                    <p className="mt-2 text-sm">
                                      {grade.aiReason}
                                    </p>
                                    {grade.aiEvidence && (
                                      <p className="mt-2 text-xs text-slate-500">
                                        Bằng chứng: {grade.aiEvidence}
                                      </p>
                                    )}
                                    {grade.aiImprovement && (
                                      <p className="mt-2 text-xs text-slate-500">
                                        Cải thiện: {grade.aiImprovement}
                                      </p>
                                    )}
                                    <p className="mt-2 text-xs font-semibold text-slate-400">
                                      Độ tin cậy AI:{" "}
                                      {(grade.aiConfidence * 100).toFixed(0)}%
                                    </p>
                                  </>
                                )}
                              </div>
                              <div className="p-4">
                                <p className="inline-flex items-center gap-2 text-sm font-black text-blue-700">
                                  <FilePenLine className="h-4 w-4" /> Kết quả
                                  cuối của Teacher
                                </p>
                                {isTeacher &&
                                reviewing.status !== "RELEASED" ? (
                                  <div className="mt-3 space-y-3">
                                    <label className="block">
                                      <span className="mb-1 block text-xs font-bold">
                                        Điểm
                                      </span>
                                      <input
                                        type="number"
                                        min={0}
                                        max={grade.maxPoints}
                                        step="0.5"
                                        value={grade.finalScore}
                                        onChange={(event) =>
                                          updateReviewCriterion(
                                            answer.answerId,
                                            grade.id,
                                            "finalScore",
                                            Number(event.target.value),
                                          )
                                        }
                                        className={fieldClass}
                                      />
                                    </label>
                                    <textarea
                                      rows={3}
                                      value={grade.finalReason}
                                      onChange={(event) =>
                                        updateReviewCriterion(
                                          answer.answerId,
                                          grade.id,
                                          "finalReason",
                                          event.target.value,
                                        )
                                      }
                                      placeholder="Lý do chấm"
                                      className={fieldClass}
                                    />
                                    <textarea
                                      rows={2}
                                      value={grade.finalEvidence || ""}
                                      onChange={(event) =>
                                        updateReviewCriterion(
                                          answer.answerId,
                                          grade.id,
                                          "finalEvidence",
                                          event.target.value,
                                        )
                                      }
                                      placeholder="Bằng chứng trong bài làm"
                                      className={fieldClass}
                                    />
                                    <textarea
                                      rows={2}
                                      value={grade.finalImprovement || ""}
                                      onChange={(event) =>
                                        updateReviewCriterion(
                                          answer.answerId,
                                          grade.id,
                                          "finalImprovement",
                                          event.target.value,
                                        )
                                      }
                                      placeholder="Gợi ý cải thiện"
                                      className={fieldClass}
                                    />
                                    <textarea
                                      rows={2}
                                      value={grade.teacherNote || ""}
                                      onChange={(event) =>
                                        updateReviewCriterion(
                                          answer.answerId,
                                          grade.id,
                                          "teacherNote",
                                          event.target.value,
                                        )
                                      }
                                      placeholder="Ghi chú riêng của Teacher"
                                      className={fieldClass}
                                    />
                                  </div>
                                ) : (
                                  <div className="mt-3 text-sm">
                                    <p className="text-2xl font-black">
                                      {grade.finalScore}/{grade.maxPoints}
                                    </p>
                                    <p className="mt-2">{grade.finalReason}</p>
                                    {grade.finalEvidence && (
                                      <p className="mt-2 text-slate-500">
                                        Bằng chứng: {grade.finalEvidence}
                                      </p>
                                    )}
                                    {grade.finalImprovement && (
                                      <p className="mt-2 text-slate-500">
                                        Cải thiện: {grade.finalImprovement}
                                      </p>
                                    )}
                                  </div>
                                )}
                              </div>
                            </div>
                          </div>
                        ))}
                      </div>
                      <div className="mt-4 grid gap-4 rounded-xl bg-violet-50 p-4 dark:bg-violet-950/20 md:grid-cols-2">
                        <div>
                          <p className="inline-flex items-center gap-2 text-sm font-black text-violet-700">
                            {answer.grading.status === "MANUAL_GRADING" ? (
                              <FilePenLine className="h-4 w-4" />
                            ) : (
                              <Sparkles className="h-4 w-4" />
                            )}
                            {answer.grading.status === "MANUAL_GRADING"
                              ? "Không sử dụng AI"
                              : "Phản hồi gốc AI"}
                          </p>
                          <p className="mt-2 whitespace-pre-wrap text-sm">
                            {answer.grading.status === "MANUAL_GRADING"
                              ? "Teacher đang trực tiếp chấm bài này."
                              : answer.grading.aiOverallFeedback}
                          </p>
                        </div>
                        <div>
                          <p className="text-sm font-black text-blue-700">
                            Phản hồi cuối
                          </p>
                          {isTeacher &&
                          reviewing.status !== "RELEASED" ? (
                            <textarea
                              rows={5}
                              value={answer.grading.finalOverallFeedback}
                              onChange={(event) =>
                                updateOverallFeedback(
                                  answer.answerId,
                                  event.target.value,
                                )
                              }
                              className={`${fieldClass} mt-2`}
                            />
                          ) : (
                            <p className="mt-2 whitespace-pre-wrap text-sm">
                              {answer.grading.finalOverallFeedback}
                            </p>
                          )}
                        </div>
                      </div>
                    </>
                  )}
                </section>
              ))}
            </div>

            {isTeacher &&
              reviewing.status !== "RELEASED" &&
              reviewing.answers.some((answer) => answer.grading) && (
              <div className="sticky bottom-3 mt-6 flex flex-wrap justify-end gap-3 rounded-2xl border border-slate-200 bg-white/95 p-3 shadow-lg backdrop-blur dark:border-slate-800 dark:bg-slate-900/95">
                <button
                  type="button"
                  disabled={working}
                  onClick={() => void saveReview()}
                  className="inline-flex items-center gap-2 rounded-xl bg-slate-700 px-4 py-2.5 text-sm font-bold text-white disabled:opacity-50"
                >
                  <Save className="h-4 w-4" /> Lưu phần đã sửa
                </button>
                {reviewing.status !== "GRADED" && (
                  <button
                    type="button"
                    disabled={working}
                    onClick={() => void approve()}
                    className="inline-flex items-center gap-2 rounded-xl bg-blue-600 px-4 py-2.5 text-sm font-bold text-white disabled:opacity-50"
                  >
                    <CheckCircle2 className="h-4 w-4" /> Duyệt điểm
                  </button>
                )}
                {reviewing.status === "GRADED" && (
                  <button
                    type="button"
                    disabled={working}
                    onClick={() => void release()}
                    className="inline-flex items-center gap-2 rounded-xl bg-emerald-600 px-4 py-2.5 text-sm font-bold text-white disabled:opacity-50"
                  >
                    <Send className="h-4 w-4" /> Công bố cho học sinh
                  </button>
                )}
              </div>
            )}
            {isTeacher && reviewing.status === "RELEASED" && (
              <div className="sticky bottom-3 mt-6 flex justify-end rounded-2xl border border-slate-200 bg-white/95 p-3 shadow-lg backdrop-blur dark:border-slate-800 dark:bg-slate-900/95">
                <button
                  type="button"
                  disabled={working}
                  onClick={() => void reopenGrading(reviewing)}
                  className="inline-flex items-center gap-2 rounded-xl bg-violet-600 px-4 py-2.5 text-sm font-bold text-white disabled:opacity-50"
                >
                  <RefreshCw className="h-4 w-4" /> Chấm lại và công bố điểm mới
                </button>
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
