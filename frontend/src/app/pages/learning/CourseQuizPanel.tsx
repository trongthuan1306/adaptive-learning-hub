import { useCallback, useEffect, useRef, useState } from "react";
import { CalendarDays, CheckCircle2, Clock3, FileQuestion, Plus, Search, Send, Trash2, Trophy, X } from "lucide-react";
import { toast } from "sonner";
import {
  getLearningErrorMessage,
  learningApi,
  type CourseQuiz,
  type CourseEnrollment,
  type CourseModule,
  type CourseSkill,
  type QuizAttemptStatus,
  type QuizAttemptResult,
} from "../../services/learningApi";
import {
  matchesCreatedDate,
  normalizeSearch,
  type DateFilter,
} from "./learningFilters";

type DraftQuestion = {
  text: string;
  explanation: string;
  skillId: number;
  points: number;
  options: Array<{ text: string; correct: boolean }>;
};

const blankQuestion = (skillId = 0): DraftQuestion => ({
  text: "",
  explanation: "",
  skillId,
  points: 1,
  options: Array.from({ length: 4 }, (_, index) => ({ text: "", correct: index === 0 })),
});

const formatRemaining = (seconds: number) => {
  const safe = Math.max(0, seconds);
  return `${String(Math.floor(safe / 60)).padStart(2, "0")}:${String(safe % 60).padStart(2, "0")}`;
};

export function CourseQuizPanel({
  courseId,
  isTeacher,
  initialAssignedStudentId,
  onlyAssessmentId,
  embedded = false,
  splitView = false,
}: {
  courseId: number;
  isTeacher: boolean;
  initialAssignedStudentId?: number;
  onlyAssessmentId?: number;
  embedded?: boolean;
  splitView?: boolean;
}) {
  const [quizzes, setQuizzes] = useState<CourseQuiz[]>([]);
  const [skills, setSkills] = useState<CourseSkill[]>([]);
  const [modules, setModules] = useState<CourseModule[]>([]);
  const [learners, setLearners] = useState<CourseEnrollment[]>([]);
  const [assignedStudentId, setAssignedStudentId] = useState(0);
  const [editor, setEditor] = useState(false);
  const [editingQuizId, setEditingQuizId] = useState<number | null>(null);
  const [title, setTitle] = useState("");
  const [duration, setDuration] = useState(30);
  const [passing, setPassing] = useState(60);
  const [questions, setQuestions] = useState<DraftQuestion[]>([]);
  const [active, setActive] = useState<{
    attemptId: number;
    expiresAt: string;
    quiz: CourseQuiz;
  } | null>(null);
  const [remainingSeconds, setRemainingSeconds] = useState(0);
  const [answers, setAnswers] = useState<Record<number, number>>({});
  const [result, setResult] = useState<QuizAttemptResult | null>(null);
  const [results, setResults] = useState<QuizAttemptResult[] | null>(null);
  const [attemptStatuses, setAttemptStatuses] = useState<QuizAttemptStatus[]>([]);
  const [resultsForQuiz, setResultsForQuiz] = useState<CourseQuiz | null>(null);
  const [history, setHistory] = useState<QuizAttemptResult[]>([]);
  const [reviewing, setReviewing] = useState<QuizAttemptResult | null>(null);
  const [working, setWorking] = useState(false);
  const [aiEditor, setAiEditor] = useState(false);
  const [scopeType, setScopeType] = useState<"LESSON" | "MODULE" | "COURSE">("LESSON");
  const [scopeId, setScopeId] = useState<number | undefined>();
  const [aiCount, setAiCount] = useState(5);
  const [difficulty, setDifficulty] = useState<"EASY" | "MEDIUM" | "HARD">("MEDIUM");
  const [searchStudent, setSearchStudent] = useState("");
  const [dateFilter, setDateFilter] = useState<DateFilter>("ALL");
  const [customFrom, setCustomFrom] = useState("");
  const [customTo, setCustomTo] = useState("");
  const answersRef = useRef<Record<number, number>>({});
  const finishedAttemptRef = useRef<number | null>(null);
  const autoSubmittingRef = useRef(false);
  const submittingRef = useRef(false);

  answersRef.current = answers;

  const load = useCallback(async () => {
    try {
      const [quizResponse, historyResponse] = await Promise.all([
        learningApi.getCourseQuizzes(courseId),
        isTeacher ? Promise.resolve({ data: [] as QuizAttemptResult[] })
          : learningApi.getMyCourseQuizAttempts(courseId),
      ]);
      setQuizzes(quizResponse.data || []);
      setHistory(historyResponse.data || []);
      if (isTeacher) {
        const [skillResponse, contentResponse, learnerResponse] = await Promise.all([
          learningApi.getCourseSkills(courseId),
          learningApi.getCourseContent(courseId),
          learningApi.getLearners(courseId),
        ]);
        const activeSkills = (skillResponse.data || []).filter((skill) => skill.status === "ACTIVE");
        setSkills(activeSkills);
        setModules(contentResponse.data || []);
        setLearners(learnerResponse.data || []);
        setAssignedStudentId((current) =>
          current || learnerResponse.data?.[0]?.learnerId || 0,
        );
      }
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể tải danh sách bài kiểm tra."));
    }
  }, [courseId, isTeacher]);

  useEffect(() => { void load(); }, [load]);

  useEffect(() => {
    if (initialAssignedStudentId) {
      setAssignedStudentId(initialAssignedStudentId);
    }
  }, [initialAssignedStudentId]);

  const openEditor = () => {
    if (!skills.length) {
      toast.error("Hãy tạo ít nhất một Course Skill trước khi tạo bài kiểm tra.");
      return;
    }
    setTitle("");
    setEditingQuizId(null);
    setQuestions([blankQuestion(skills[0].id)]);
    setEditor(true);
  };

  const openQuizEditor = (quiz: CourseQuiz) => {
    setEditingQuizId(quiz.id);
    setTitle(quiz.title);
    setDuration(quiz.durationMinutes);
    setPassing(quiz.passingScore);
    setQuestions(
      quiz.questions.map((question) => ({
        text: question.text,
        explanation: question.explanation || "",
        skillId: question.skillId,
        points: question.points,
        options: question.options.map((option) => ({
          text: option.text,
          correct: Boolean(option.correct),
        })),
      })),
    );
    setEditor(true);
  };

  const updateQuestion = (index: number, patch: Partial<DraftQuestion>) =>
    setQuestions((current) => current.map((question, i) => i === index ? { ...question, ...patch } : question));

  const updateOption = (questionIndex: number, optionIndex: number, text: string) =>
    setQuestions((current) => current.map((question, i) => i !== questionIndex ? question : {
      ...question,
      options: question.options.map((option, j) => j === optionIndex ? { ...option, text } : option),
    }));

  const selectCorrect = (questionIndex: number, optionIndex: number) =>
    setQuestions((current) => current.map((question, i) => i !== questionIndex ? question : {
      ...question,
      options: question.options.map((option, j) => ({ ...option, correct: j === optionIndex })),
    }));

  const save = async () => {
    if (!title.trim() || questions.some((q) => !q.text.trim() || q.options.some((o) => !o.text.trim()))) {
      toast.error("Vui lòng nhập đầy đủ câu hỏi và 4 đáp án.");
      return;
    }
    setWorking(true);
    try {
      if (editingQuizId) {
        await learningApi.updateCourseQuiz(courseId, editingQuizId, {
          title: title.trim(),
          durationMinutes: duration,
          passingScore: passing,
          questions,
        });
        toast.success("Đã lưu chỉnh sửa Quiz.");
      } else {
        await learningApi.createManualCourseQuiz(courseId, {
          title: title.trim(), durationMinutes: duration, passingScore: passing,
          assignedStudentId: assignedStudentId || undefined, questions,
        });
        toast.success("Đã tạo bản nháp bài kiểm tra.");
      }
      setEditor(false);
      await load();
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể tạo bài kiểm tra."));
    } finally { setWorking(false); }
  };

  const publish = async (quiz: CourseQuiz) => {
    setWorking(true);
    try {
      await learningApi.publishCourseQuiz(courseId, quiz.id);
      toast.success("Đã phát hành bài kiểm tra cho học sinh.");
      await load();
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể phát hành bài kiểm tra."));
    } finally { setWorking(false); }
  };

  const deleteQuiz = async (quiz: CourseQuiz) => {
    if (quiz.status !== "DRAFT") return;
    if (!window.confirm(`Xóa bản nháp "${quiz.title}"?`)) return;
    setWorking(true);
    try {
      await learningApi.deleteCourseQuiz(courseId, quiz.id);
      toast.success("Đã xóa bản nháp Quiz.");
      await load();
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể xóa Quiz."));
    } finally {
      setWorking(false);
    }
  };

  const generateAi = async () => {
    if (scopeType !== "COURSE" && !scopeId) {
      toast.error("Hãy chọn Module hoặc Lesson.");
      return;
    }
    setWorking(true);
    try {
      await learningApi.generateCourseQuiz(courseId, {
        scopeType, scopeId: scopeType === "COURSE" ? undefined : scopeId,
        questionCount: aiCount, difficulty,
        assignedStudentId: assignedStudentId || undefined,
      });
      toast.success("AI đã tạo bản nháp. Teacher có thể kiểm tra trước khi phát hành.");
      setAiEditor(false);
      await load();
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "AI không thể tạo bài kiểm tra."));
    } finally { setWorking(false); }
  };

  const start = async (quiz: CourseQuiz) => {
    try {
      const response = await learningApi.startCourseQuiz(courseId, quiz.id);
      finishedAttemptRef.current = null;
      autoSubmittingRef.current = false;
      setActive({
        attemptId: response.data.attemptId,
        expiresAt: response.data.expiresAt,
        quiz: response.data.quiz,
      });
      setAnswers({});
      setResult(null);
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể bắt đầu bài kiểm tra."));
    }
  };

  const submit = async (auto = false) => {
    if (!active || submittingRef.current) return;
    submittingRef.current = true;
    autoSubmittingRef.current = true;
    setWorking(true);
    try {
      const response = await learningApi.submitCourseQuiz(
        courseId, active.quiz.id, active.attemptId,
        active.quiz.questions.map((question) => ({
          questionId: question.id, optionId: answersRef.current[question.id],
        })),
      );
      finishedAttemptRef.current = active.attemptId;
      setResult(response.data);
      setActive(null);
      if (auto) toast.info("Đã hết giờ. Hệ thống đã tự động nộp bài.");
      await load();
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể nộp bài."));
    } finally {
      submittingRef.current = false;
      setWorking(false);
    }
  };

  const showResults = async (quiz: CourseQuiz) => {
    try {
      const [resultResponse, statusResponse] = await Promise.all([
        learningApi.getCourseQuizResults(courseId, quiz.id),
        learningApi.getCourseQuizAttemptStatuses(courseId, quiz.id),
      ]);
      setResults(resultResponse.data || []);
      setAttemptStatuses(statusResponse.data || []);
      setResultsForQuiz(quiz);
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể tải kết quả."));
    }
  };

  const cancelActive = async () => {
    if (!active || working) return;
    setWorking(true);
    try {
      await learningApi.cancelCourseQuizAttempt(
        courseId, active.quiz.id, active.attemptId,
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

  const resetAttempt = async (status: QuizAttemptStatus) => {
    if (!resultsForQuiz || !status.attemptId) return;
    setWorking(true);
    try {
      await learningApi.resetCourseQuizAttempt(
        courseId, resultsForQuiz.id, status.attemptId,
      );
      toast.success(`Đã cho ${status.studentName} làm lại. Điểm/lượt cũ đã được vô hiệu hóa.`);
      await showResults(resultsForQuiz);
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể mở lượt làm lại."));
    } finally {
      setWorking(false);
    }
  };

  const toggleReview = async (quiz: CourseQuiz) => {
    setWorking(true);
    try {
      await learningApi.setCourseQuizReview(courseId, quiz.id, !quiz.reviewEnabled);
      toast.success(!quiz.reviewEnabled
        ? "Học sinh đã có thể xem lại đáp án và lời giải."
        : "Đã tắt quyền xem lại đáp án.");
      await load();
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể đổi quyền xem lại."));
    } finally { setWorking(false); }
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
    const quizId = active.quiz.id;
    const cancelOnExit = () => {
      if (finishedAttemptRef.current !== attemptId) {
        void learningApi.cancelCourseQuizAttempt(courseId, quizId, attemptId);
      }
    };
    window.addEventListener("beforeunload", cancelOnExit);
    return () => {
      window.removeEventListener("beforeunload", cancelOnExit);
      cancelOnExit();
    };
  }, [active?.attemptId, courseId]);

  return (
    <section className="rounded-[1.75rem] border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <p className="text-sm font-bold text-violet-600">Đánh giá năng lực</p>
          <h2 className="mt-1 text-xl font-black">Bài kiểm tra</h2>
          <p className="mt-1 text-sm text-slate-500">Chấm điểm trên server và phân loại kết quả theo Course Skill.</p>
        </div>
        {isTeacher && !embedded && <div className="flex gap-2">
          <button onClick={() => { setScopeId(modules[0]?.lessons[0]?.id); setAiEditor(true); }} className="rounded-xl border border-violet-200 px-4 py-2.5 text-sm font-bold text-violet-700">Tạo bằng AI</button>
          <button onClick={openEditor} className="inline-flex items-center gap-2 rounded-xl bg-violet-600 px-4 py-2.5 text-sm font-bold text-white">
            <Plus className="h-4 w-4" /> Tạo thủ công
          </button>
        </div>}
      </div>

      {isTeacher && !embedded && (
        <div className="mt-5 rounded-2xl bg-slate-50 p-4 dark:bg-slate-800/60">
          <div className="grid gap-3 lg:grid-cols-[1fr_190px_auto]">
            <label className="relative">
              <Search className="absolute left-3 top-3 h-4 w-4 text-slate-400" />
              <input
                value={searchStudent}
                onChange={(event) => setSearchStudent(event.target.value)}
                placeholder="Tất cả học sinh hoặc tìm tên/email"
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
              <CalendarDays className="h-4 w-4" /> Lọc Quiz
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
        className={`mt-5 space-y-3 ${
          splitView
            ? "max-h-[calc(100vh-15rem)] overflow-y-auto pr-2"
            : ""
        }`}
      >
        {!quizzes.length && <div className="rounded-2xl border border-dashed p-8 text-center text-sm text-slate-500">Chưa có bài kiểm tra.</div>}
        {quizzes
          .filter((quiz) => !onlyAssessmentId || quiz.id === onlyAssessmentId)
          .filter((quiz) => {
            const searchValue = normalizeSearch(searchStudent);
            const learner = learners.find(
              (item) => item.learnerId === quiz.assignedStudentId,
            );
            const identity = `${quiz.assignedStudentName || "Tất cả học sinh"} ${learner?.learnerEmail || ""}`
              .toLocaleLowerCase("vi");
            return (
              (!searchValue || identity.includes(searchValue)) &&
              matchesCreatedDate(
                quiz.createdAt,
                dateFilter,
                customFrom,
                customTo,
              )
            );
          })
          .map((quiz) => (
          <article key={quiz.id} className="flex flex-wrap items-center gap-4 rounded-2xl border border-slate-200 p-4 dark:border-slate-700">
            <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-violet-50 text-violet-600"><FileQuestion /></div>
            <div className="min-w-0 flex-1">
              <h3 className="font-black">{quiz.title}</h3>
              <p className="mt-1 text-xs text-slate-500">{quiz.questionCount} câu · {quiz.durationMinutes} phút · Đạt từ {quiz.passingScore}%</p>
              <p className="mt-1 text-xs text-slate-400">
                Tạo lúc {new Date(quiz.createdAt).toLocaleString("vi-VN")}
              </p>
              {isTeacher && (
                <p className="mt-1 text-xs font-bold text-blue-600">
                  Giao cho: {quiz.assignedStudentName || "Tất cả học sinh"}
                </p>
              )}
            </div>
            <span className={`rounded-full px-3 py-1 text-xs font-bold ${quiz.status === "PUBLISHED" ? "bg-emerald-50 text-emerald-700" : "bg-amber-50 text-amber-700"}`}>
              {quiz.status === "PUBLISHED" ? "Đã phát hành" : "Bản nháp"}
            </span>
            {isTeacher ? <>
              {quiz.status === "DRAFT" && !quiz.learningPathId && <button disabled={working} onClick={() => void publish(quiz)} className="rounded-xl bg-emerald-600 px-3 py-2 text-xs font-bold text-white">Phát hành</button>}
              {quiz.status === "DRAFT" && <button disabled={working} onClick={() => openQuizEditor(quiz)} className="rounded-xl border border-blue-200 px-3 py-2 text-xs font-bold text-blue-700">Chỉnh sửa</button>}
              {quiz.status === "DRAFT" && !quiz.learningPathId && <button disabled={working} onClick={() => void deleteQuiz(quiz)} className="inline-flex items-center gap-1 rounded-xl border border-rose-200 px-3 py-2 text-xs font-bold text-rose-700"><Trash2 className="h-4 w-4" /> Xóa</button>}
              <button disabled={working} onClick={() => void toggleReview(quiz)} className={`rounded-xl px-3 py-2 text-xs font-bold ${quiz.reviewEnabled ? "bg-blue-50 text-blue-700" : "border text-slate-600"}`}>
                {quiz.reviewEnabled ? "Đang cho xem lại" : "Không cho xem lại"}
              </button>
              <button onClick={() => void showResults(quiz)} className="rounded-xl border px-3 py-2 text-xs font-bold">Xem điểm</button>
            </> : (() => {
              const usedAttempt = quiz.attemptUsed
                || history.some((attempt) => attempt.quizId === quiz.id)
                || result?.quizId === quiz.id;
              return <button
                disabled={usedAttempt || working}
                onClick={() => void start(quiz)}
                className="rounded-xl bg-blue-600 px-4 py-2 text-xs font-bold text-white disabled:cursor-not-allowed disabled:bg-slate-300"
              >
                {usedAttempt ? "Đã dùng lượt" : "Làm bài"}
              </button>;
            })()}
            {isTeacher && quiz.status === "DRAFT" && <details className="w-full rounded-xl bg-slate-50 p-3 text-sm">
              <summary className="cursor-pointer font-bold">Kiểm tra câu hỏi trước khi phát hành</summary>
              <div className="mt-3 space-y-3">{quiz.questions.map((question, index) =>
                <div key={question.id} className="rounded-xl bg-white p-3">
                  <p className="font-bold">{index + 1}. {question.text} <span className="text-xs text-violet-600">· {question.skillName}</span></p>
                  <div className="mt-2 grid gap-1 sm:grid-cols-2">{question.options.map((option) =>
                    <span key={option.id} className={option.correct ? "font-bold text-emerald-700" : "text-slate-600"}>{option.correct ? "✓ " : "○ "}{option.text}</span>
                  )}</div>
                </div>
              )}</div>
            </details>}
          </article>
        ))}
      </div>

      {result && <div className="mt-5 rounded-2xl bg-blue-50 p-5">
        <div className="flex items-center gap-2 font-black"><Trophy className="text-amber-500" /> Kết quả: {result.percentage.toFixed(1)}% — {result.passed ? "Đạt" : "Chưa đạt"}</div>
        <div className="mt-3 grid gap-2 sm:grid-cols-2">{result.skills.map((skill) =>
          <div key={skill.skillId} className="rounded-xl bg-white p-3 text-sm"><b>{skill.skillName}</b>: {skill.score.toFixed(0)}% · {skill.classification}</div>
        )}</div>
        {result.reviewAllowed && <button onClick={() => setReviewing(result)} className="mt-3 rounded-xl bg-white px-4 py-2 text-sm font-bold text-blue-700">Xem lại đáp án và lời giải</button>}
      </div>}

      {!isTeacher && history.length > 0 && <div className="mt-7 border-t pt-5">
        <h3 className="font-black">Điểm các bài đã làm</h3>
        <div className="mt-3 space-y-2">{history.map((attempt) =>
          <div key={attempt.attemptId} className="flex flex-wrap items-center gap-3 rounded-xl bg-slate-50 p-3">
            <div className="min-w-0 flex-1"><b>Lần làm #{attempt.attemptId}</b><p className="text-xs text-slate-500">{new Date(attempt.submittedAt).toLocaleString()} · {Math.ceil(attempt.durationSeconds / 60)} phút</p></div>
            <b className={attempt.passed ? "text-emerald-600" : "text-rose-600"}>{attempt.percentage.toFixed(1)}%</b>
            {attempt.reviewAllowed
              ? <button onClick={() => setReviewing(attempt)} className="rounded-lg bg-blue-600 px-3 py-2 text-xs font-bold text-white">Xem lại bài</button>
              : <span className="text-xs text-slate-400">Teacher chưa cho xem đáp án</span>}
          </div>
        )}</div>
      </div>}

      {editor && <div className="fixed inset-0 z-[10000] overflow-y-auto bg-slate-950/60 p-4">
        <div className="mx-auto my-8 max-w-3xl rounded-3xl bg-white p-6 dark:bg-slate-900">
          <div className="flex justify-between"><h2 className="text-2xl font-black">Tạo bài kiểm tra</h2><button onClick={() => setEditor(false)}><X /></button></div>
          <div className="mt-5 grid gap-3 sm:grid-cols-3">
            <input value={title} onChange={(e) => setTitle(e.target.value)} placeholder="Tên bài kiểm tra" className="rounded-xl border p-3 sm:col-span-3" />
            <label className="text-sm font-bold sm:col-span-3">
              Giao riêng cho học sinh
              <select
                value={assignedStudentId}
                onChange={(e) => setAssignedStudentId(Number(e.target.value))}
                className="mt-1 w-full rounded-xl border p-3"
              >
                <option value={0}>Tất cả học sinh</option>
                {learners.map((learner) => (
                  <option key={learner.learnerId} value={learner.learnerId}>
                    {learner.learnerName}
                  </option>
                ))}
              </select>
            </label>
            <label className="text-sm font-bold">Thời gian (phút)<input type="number" min={1} value={duration} onChange={(e) => setDuration(Number(e.target.value))} className="mt-1 w-full rounded-xl border p-3" /></label>
            <label className="text-sm font-bold">Điểm đạt (%)<input type="number" min={0} max={100} value={passing} onChange={(e) => setPassing(Number(e.target.value))} className="mt-1 w-full rounded-xl border p-3" /></label>
          </div>
          <div className="mt-5 space-y-5">{questions.map((question, qi) =>
            <div key={qi} className="rounded-2xl border p-4">
              <div className="flex gap-3">
                <input value={question.text} onChange={(e) => updateQuestion(qi, { text: e.target.value })} placeholder={`Câu hỏi ${qi + 1}`} className="flex-1 rounded-xl border p-3" />
                <select value={question.skillId} onChange={(e) => updateQuestion(qi, { skillId: Number(e.target.value) })} className="rounded-xl border p-3">
                  {skills.map((skill) => <option key={skill.id} value={skill.id}>{skill.name}</option>)}
                </select>
              </div>
              <div className="mt-3 grid gap-2 sm:grid-cols-2">{question.options.map((option, oi) =>
                <label key={oi} className="flex items-center gap-2 rounded-xl border p-2">
                  <input type="radio" name={`correct-${qi}`} checked={option.correct} onChange={() => selectCorrect(qi, oi)} />
                  <input value={option.text} onChange={(e) => updateOption(qi, oi, e.target.value)} placeholder={`Đáp án ${oi + 1}`} className="min-w-0 flex-1 bg-transparent p-1 outline-none" />
                </label>
              )}</div>
              <textarea value={question.explanation} onChange={(e) => updateQuestion(qi, { explanation: e.target.value })} placeholder="Giải thích đáp án (không bắt buộc)" className="mt-3 w-full rounded-xl border p-3" />
            </div>
          )}</div>
          <button onClick={() => setQuestions((q) => [...q, blankQuestion(skills[0].id)])} className="mt-4 rounded-xl border px-4 py-2 text-sm font-bold"><Plus className="mr-1 inline h-4 w-4" /> Thêm câu</button>
          <button disabled={working} onClick={() => void save()} className="mt-4 w-full rounded-xl bg-violet-600 py-3 font-bold text-white"><Send className="mr-2 inline h-4 w-4" /> Lưu bản nháp</button>
        </div>
      </div>}

      {aiEditor && <div className="fixed inset-0 z-[10000] flex items-center justify-center bg-slate-950/60 p-4">
        <div className="w-full max-w-lg rounded-3xl bg-white p-6">
          <div className="flex justify-between"><div><h2 className="text-2xl font-black">AI tạo bài kiểm tra</h2><p className="mt-1 text-sm text-slate-500">Câu hỏi được lưu ở bản nháp để Teacher duyệt.</p></div><button onClick={() => setAiEditor(false)}><X /></button></div>
          <label className="mt-5 block text-sm font-bold">Phạm vi
            <select value={scopeType} onChange={(e) => {
              const value = e.target.value as typeof scopeType;
              setScopeType(value);
              setScopeId(value === "LESSON" ? modules[0]?.lessons[0]?.id : value === "MODULE" ? modules[0]?.id : undefined);
            }} className="mt-1 w-full rounded-xl border p-3">
              <option value="LESSON">Một Lesson</option><option value="MODULE">Một Module</option><option value="COURSE">Toàn Course</option>
            </select>
          </label>
          <label className="mt-3 block text-sm font-bold">
            Giao riêng cho học sinh
            <select
              value={assignedStudentId}
              onChange={(e) => setAssignedStudentId(Number(e.target.value))}
              className="mt-1 w-full rounded-xl border p-3"
            >
              <option value={0}>Tất cả học sinh</option>
              {learners.map((learner) => (
                <option key={learner.learnerId} value={learner.learnerId}>
                  {learner.learnerName}
                </option>
              ))}
            </select>
          </label>
          {scopeType === "MODULE" && <select value={scopeId} onChange={(e) => setScopeId(Number(e.target.value))} className="mt-3 w-full rounded-xl border p-3">{modules.map((module) => <option key={module.id} value={module.id}>{module.title}</option>)}</select>}
          {scopeType === "LESSON" && <select value={scopeId} onChange={(e) => setScopeId(Number(e.target.value))} className="mt-3 w-full rounded-xl border p-3">{modules.flatMap((module) => module.lessons.map((lesson) => <option key={lesson.id} value={lesson.id}>{module.title} · {lesson.title}</option>))}</select>}
          <div className="mt-3 grid grid-cols-2 gap-3">
            <label className="text-sm font-bold">Số câu<input type="number" min={1} max={20} value={aiCount} onChange={(e) => setAiCount(Number(e.target.value))} className="mt-1 w-full rounded-xl border p-3" /></label>
            <label className="text-sm font-bold">Độ khó<select value={difficulty} onChange={(e) => setDifficulty(e.target.value as typeof difficulty)} className="mt-1 w-full rounded-xl border p-3"><option value="EASY">Dễ</option><option value="MEDIUM">Trung bình</option><option value="HARD">Khó</option></select></label>
          </div>
          <button disabled={working} onClick={() => void generateAi()} className="mt-5 w-full rounded-xl bg-violet-600 py-3 font-bold text-white">{working ? "AI đang tạo..." : "Tạo bản nháp bằng AI"}</button>
        </div>
      </div>}

      {active && <div className="fixed inset-0 z-[10000] overflow-y-auto bg-slate-950/70 p-4">
        <div className="mx-auto my-8 max-w-3xl rounded-3xl bg-white p-6">
          <div className="flex justify-between gap-4">
            <div>
              <h2 className="text-2xl font-black">{active.quiz.title}</h2>
              <p className={`mt-1 flex items-center gap-1 text-sm font-black ${remainingSeconds <= 60 ? "text-rose-600" : "text-blue-600"}`}>
                <Clock3 className="h-4 w-4" /> Còn lại {formatRemaining(remainingSeconds)}
              </p>
            </div>
            <button
              type="button"
              disabled={working}
              onClick={() => void cancelActive()}
              className="h-10 rounded-xl border px-3 text-sm font-bold text-rose-600 disabled:opacity-50"
              title="Thoát sẽ hủy bài và vẫn tính là đã dùng lượt"
            >
              Thoát và hủy
            </button>
          </div>
          <div className="mt-6 space-y-5">{active.quiz.questions.map((question, index) =>
            <div key={question.id} className="rounded-2xl border p-4">
              <p className="font-bold">{index + 1}. {question.text}</p>
              <div className="mt-3 space-y-2">{question.options.map((option) =>
                <label key={option.id} className="flex cursor-pointer gap-3 rounded-xl border p-3">
                  <input type="radio" name={`question-${question.id}`} checked={answers[question.id] === option.id} onChange={() => setAnswers({ ...answers, [question.id]: option.id })} />
                  {option.text}
                </label>
              )}</div>
            </div>
          )}</div>
          <button disabled={working} onClick={() => void submit()} className="mt-5 w-full rounded-xl bg-blue-600 py-3 font-bold text-white"><CheckCircle2 className="mr-2 inline h-5 w-5" /> Nộp bài</button>
        </div>
      </div>}

      {results && <div className="fixed inset-0 z-[10000] overflow-y-auto bg-slate-950/60 p-4" onClick={() => setResults(null)}>
        <div className="mx-auto my-8 max-w-4xl rounded-3xl bg-white p-6" onClick={(e) => e.stopPropagation()}>
          <div className="flex justify-between"><h2 className="text-2xl font-black">Kết quả học sinh</h2><button onClick={() => setResults(null)}><X /></button></div>
          <div className="mt-5 space-y-3">{!attemptStatuses.length && <p className="text-slate-500">Chưa có học sinh trong khóa học.</p>}
            {attemptStatuses.map((status) => {
              const item = results.find((candidate) => candidate.attemptId === status.attemptId);
              return <div key={status.studentId} className="rounded-2xl border p-4">
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div><b>{status.studentName}</b><p className="text-xs text-slate-500">{status.studentEmail}</p></div>
                  <div className="flex items-center gap-2">
                    <span className="rounded-full bg-slate-100 px-3 py-1 text-xs font-bold">
                      {status.status === "NOT_STARTED" ? "Chưa làm"
                        : status.status === "IN_PROGRESS" ? "Đang làm"
                          : status.status === "CANCELLED" ? "Đã hủy" : "Đã nộp"}
                    </span>
                    {status.canReset && status.attemptId && <button
                      type="button"
                      disabled={working}
                      onClick={() => void resetAttempt(status)}
                      className="rounded-xl bg-amber-500 px-3 py-2 text-xs font-bold text-white disabled:opacity-50"
                    >
                      Cho làm lại
                    </button>}
                  </div>
                </div>
                {item && <>
                  <b className={`mt-3 block ${item.passed ? "text-emerald-600" : "text-rose-600"}`}>
                    {item.percentage.toFixed(1)}% · {item.passed ? "Đạt" : "Chưa đạt"}
                  </b>
                  <p className="mt-1 text-xs text-slate-500">Thời gian: {Math.ceil(item.durationSeconds / 60)} phút</p>
                  <div className="mt-3 flex flex-wrap gap-2">{item.skills.map((skill) => <span key={skill.skillId} className={`rounded-full px-3 py-1 text-xs font-bold ${skill.score < 60 ? "bg-rose-50 text-rose-700" : "bg-emerald-50 text-emerald-700"}`}>{skill.skillName}: {skill.score.toFixed(0)}%</span>)}</div>
                </>}
              </div>;
            })}
          </div>
        </div>
      </div>}

      {reviewing && <div className="fixed inset-0 z-[10000] overflow-y-auto bg-slate-950/60 p-4" onClick={() => setReviewing(null)}>
        <div className="mx-auto my-8 max-w-3xl rounded-3xl bg-white p-6" onClick={(e) => e.stopPropagation()}>
          <div className="flex justify-between"><div><h2 className="text-2xl font-black">Xem lại bài làm</h2><p className="text-sm text-slate-500">Điểm: {reviewing.percentage.toFixed(1)}%</p></div><button onClick={() => setReviewing(null)}><X /></button></div>
          <div className="mt-5 space-y-4">{reviewing.answerReviews.map((answer, index) =>
            <div key={answer.questionId} className={`rounded-2xl border p-4 ${answer.correct ? "border-emerald-200" : "border-rose-200"}`}>
              <div className="flex justify-between gap-3"><p className="font-bold">{index + 1}. {answer.questionText}</p><span className={`text-xs font-black ${answer.correct ? "text-emerald-600" : "text-rose-600"}`}>{answer.correct ? "ĐÚNG" : "SAI"}</span></div>
              <p className="mt-3 text-sm">Bạn chọn: <b>{answer.selectedOptionText || "Không chọn"}</b></p>
              {!answer.correct && <p className="mt-1 text-sm text-emerald-700">Đáp án đúng: <b>{answer.correctOptionText}</b></p>}
              {answer.explanation && <div className="mt-3 rounded-xl bg-slate-50 p-3 text-sm"><b>Giải thích:</b> {answer.explanation}</div>}
              {answer.skillName && <p className="mt-2 text-xs font-bold text-violet-600">Skill: {answer.skillName}</p>}
            </div>
          )}</div>
        </div>
      </div>}
    </section>
  );
}
