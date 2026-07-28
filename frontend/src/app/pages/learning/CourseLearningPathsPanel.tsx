import { useCallback, useEffect, useState, type ReactNode } from "react";
import {
  BookOpenCheck,
  CalendarDays,
  CheckCircle2,
  Clock3,
  FilePenLine,
  FileQuestion,
  ExternalLink,
  RefreshCcw,
  Rocket,
  Save,
  Search,
  Send,
  Sparkles,
  Target,
  Trash2,
  X,
} from "lucide-react";
import { toast } from "sonner";
import { documentApi } from "../../services/documentApi";
import { CourseEssayPanel } from "./CourseEssayPanel";
import { CourseQuizPanel } from "./CourseQuizPanel";
import {
  matchesCreatedDate,
  normalizeSearch,
  type DateFilter,
} from "./learningFilters";
import {
  getLearningErrorMessage,
  learningApi,
  type CourseEnrollment,
  type CourseModule,
  type LearningPath,
  type LearningPathActivity,
} from "../../services/learningApi";

type Props = {
  courseId: number;
  isTeacher: boolean;
  onOpenAssessments?: (studentId: number) => void;
};

const INPUT =
  "w-full rounded-xl border border-slate-200 bg-white px-3 py-2.5 text-sm outline-none focus:border-blue-500 focus:ring-4 focus:ring-blue-500/10 dark:border-slate-700 dark:bg-slate-800";

export function CourseLearningPathsPanel({
  courseId,
  isTeacher,
  onOpenAssessments,
}: Props) {
  const [paths, setPaths] = useState<LearningPath[]>([]);
  const [modules, setModules] = useState<CourseModule[]>([]);
  const [learners, setLearners] = useState<CourseEnrollment[]>([]);
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [draft, setDraft] = useState<LearningPath | null>(null);
  const [selectedStudentIds, setSelectedStudentIds] = useState<number[]>([]);
  const [scopeType, setScopeType] = useState<"MODULE" | "COURSE">("COURSE");
  const [scopeId, setScopeId] = useState(0);
  const [dueAt, setDueAt] = useState("");
  const [autoRegenerate, setAutoRegenerate] = useState(false);
  const [regenerationIntervalDays, setRegenerationIntervalDays] = useState(2);
  const [loading, setLoading] = useState(true);
  const [working, setWorking] = useState(false);
  const [searchStudent, setSearchStudent] = useState("");
  const [dateFilter, setDateFilter] = useState<DateFilter>("ALL");
  const [customFrom, setCustomFrom] = useState("");
  const [customTo, setCustomTo] = useState("");
  const [openedAssessment, setOpenedAssessment] = useState<{
    id: number;
    type: "MULTIPLE_CHOICE" | "ESSAY";
  } | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const [pathResult, moduleResult, learnerResult] = await Promise.all([
        learningApi.getLearningPaths(courseId),
        learningApi.getCourseContent(courseId),
        isTeacher
          ? learningApi.getLearners(courseId)
          : Promise.resolve({ data: [] as CourseEnrollment[] }),
      ]);
      setPaths(pathResult.data);
      setModules(moduleResult.data);
      setLearners(learnerResult.data);
      if (isTeacher && learnerResult.data.length) {
        setSelectedStudentIds((current) =>
          current.length ? current : [learnerResult.data[0].learnerId],
        );
      }
      if (moduleResult.data.length) {
        setScopeId((current) => current || moduleResult.data[0].id);
      }
      const selected =
        pathResult.data.find((item) => item.id === selectedId) ??
        pathResult.data[0] ??
        null;
      setSelectedId(selected?.id ?? null);
      setDraft(selected ? clonePath(selected) : null);
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể tải lộ trình học."));
    } finally {
      setLoading(false);
    }
  }, [courseId, isTeacher, selectedId]);

  useEffect(() => {
    void load();
    // selectedId is synchronized inside load; reloading on every selection
    // would overwrite teacher edits.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [courseId, isTeacher]);

  const selectPath = (path: LearningPath) => {
    setSelectedId(path.id);
    setDraft(clonePath(path));
  };

  const replacePath = (path: LearningPath) => {
    setPaths((current) => {
      const exists = current.some((item) => item.id === path.id);
      return exists
        ? current.map((item) => (item.id === path.id ? path : item))
        : [path, ...current];
    });
    setSelectedId(path.id);
    setDraft(clonePath(path));
  };

  const generateAssessments = async (path: LearningPath) => {
    const failures: string[] = [];
    const assessmentScope = {
      scopeType: path.scopeType,
      scopeId: path.scopeType === "MODULE" ? path.scopeId ?? undefined : undefined,
    };
    if (path.finalQuizEnabled && path.finalQuizQuestionCount > 0) {
      try {
        await learningApi.generateCourseQuiz(courseId, {
          ...assessmentScope,
          questionCount: path.finalQuizQuestionCount,
          difficulty: path.difficulty,
          assignedStudentId: path.studentId,
          learningPathId: path.id,
        });
      } catch {
        failures.push("Quiz");
      }
    }
    if (path.finalEssayEnabled && path.finalEssayQuestionCount > 0) {
      try {
        const essayDraft = await learningApi.generateCourseEssayDraft(courseId, {
          ...assessmentScope,
          mode: "PRESERVE_AND_FILL",
          questionCount: path.finalEssayQuestionCount,
          difficulty: path.difficulty,
          title: `Tự luận cuối lộ trình - ${path.title}`,
          questions: [],
        });
        await learningApi.createCourseEssay(courseId, {
          title: essayDraft.data.title || `Tự luận cuối lộ trình - ${path.title}`,
          durationMinutes: 30,
          passingScore: 60,
          reviewEnabled: false,
          assignedStudentId: path.studentId,
          learningPathId: path.id,
          questions: essayDraft.data.questions,
        });
      } catch {
        failures.push("Tự luận");
      }
    }
    return failures;
  };

  const generate = async () => {
    if (!selectedStudentIds.length) {
      toast.error("Hãy chọn học sinh.");
      return;
    }
    if (scopeType === "MODULE" && !scopeId) {
      toast.error("Hãy chọn module.");
      return;
    }
    if (autoRegenerate && !dueAt) {
      toast.error("Tự tạo chu kỳ tiếp theo cần có hạn hoàn thành.");
      return;
    }
    setWorking(true);
    let succeeded = 0;
    const failedNames: string[] = [];
    for (const selectedStudentId of selectedStudentIds) {
      try {
        const { data } = await learningApi.generateLearningPath(courseId, {
          studentId: selectedStudentId,
          scopeType,
          scopeId: scopeType === "MODULE" ? scopeId : undefined,
          dueAt: dueAt || undefined,
          autoRegenerate,
          regenerationIntervalDays: autoRegenerate
            ? regenerationIntervalDays
            : undefined,
        });
        replacePath(data);
        const assessmentFailures = await generateAssessments(data);
        if (assessmentFailures.length) {
          toast.error(
            `${assessmentFailures.join(" và ")} của ${data.studentName} chưa tạo được. Lộ trình vẫn ở bản nháp.`,
          );
        }
        succeeded += 1;
      } catch {
        failedNames.push(
          learners.find((item) => item.learnerId === selectedStudentId)
            ?.learnerName ?? `#${selectedStudentId}`,
        );
      }
    }
    if (succeeded) {
      toast.success(`Đã tạo ${succeeded} bản nháp lộ trình.`);
    }
    if (failedNames.length) {
      toast.error(`Không thể tạo cho: ${failedNames.join(", ")}.`);
    }
    setWorking(false);
  };

  const save = async () => {
    if (!draft || draft.status !== "DRAFT") return;
    setWorking(true);
    try {
      const { data } = await learningApi.updateLearningPath(
        courseId,
        draft.id,
        {
          title: draft.title,
          rationale: draft.rationale,
          targetMastery: draft.targetMastery,
          dueAt: draft.dueAt || undefined,
          autoRegenerate: draft.autoRegenerate,
          regenerationIntervalDays: draft.autoRegenerate
            ? draft.regenerationIntervalDays || 2
            : undefined,
          activities: draft.activities.map((activity) => ({
            type: activity.type,
            title: activity.title,
            objective: activity.objective,
            instructions: activity.instructions,
            completionCriteria: activity.completionCriteria,
            skillIds: activity.skillIds,
            sourceChunkIds: activity.sources.map((source) => source.chunkId),
          })),
        },
      );
      replacePath(data);
      toast.success("Đã lưu các chỉnh sửa của teacher.");
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể lưu lộ trình."));
    } finally {
      setWorking(false);
    }
  };

  const publish = async () => {
    if (!draft) return;
    setWorking(true);
    try {
      const { data } = await learningApi.publishLearningPath(courseId, draft.id);
      replacePath(data);
      toast.success("Đã giao lộ trình cho học sinh.");
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể giao lộ trình."));
    } finally {
      setWorking(false);
    }
  };

  const deletePath = async () => {
    if (!draft || draft.status !== "DRAFT") return;
    if (!window.confirm(`Xóa bản nháp "${draft.title}"?`)) return;
    setWorking(true);
    try {
      await learningApi.deleteLearningPath(courseId, draft.id);
      const remaining = paths.filter((item) => item.id !== draft.id);
      setPaths(remaining);
      setSelectedId(remaining[0]?.id ?? null);
      setDraft(remaining[0] ? clonePath(remaining[0]) : null);
      toast.success("Đã xóa bản nháp lộ trình.");
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể xóa lộ trình."));
    } finally {
      setWorking(false);
    }
  };

  const completeActivity = async (pathId: number, activityId: number) => {
    setWorking(true);
    try {
      const { data } = await learningApi.completeLearningPathActivity(
        courseId,
        pathId,
        activityId,
      );
      replacePath(data);
      toast.success("Đã ghi nhận hoàn thành hoạt động.");
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể cập nhật hoạt động."));
    } finally {
      setWorking(false);
    }
  };

  const resetAssessment = async (assessmentId: number) => {
    if (!draft) return;
    if (!window.confirm("Cho học sinh làm lại bài đánh giá này?")) return;
    setWorking(true);
    try {
      const { data } = await learningApi.resetLearningPathAssessment(
        courseId,
        draft.id,
        assessmentId,
      );
      replacePath(data);
      toast.success("Đã mở một lượt làm lại cho học sinh.");
    } catch (error) {
      toast.error(
        getLearningErrorMessage(error, "Không thể cho học sinh làm lại."),
      );
    } finally {
      setWorking(false);
    }
  };

  const updateActivity = (
    activityId: number,
    patch: Partial<LearningPathActivity>,
  ) => {
    if (!draft) return;
    setDraft({
      ...draft,
      activities: draft.activities.map((activity) =>
        activity.id === activityId ? { ...activity, ...patch } : activity,
      ),
    });
  };

  if (loading) {
    return (
      <div className="h-96 animate-pulse rounded-[1.75rem] bg-slate-200 dark:bg-slate-800" />
    );
  }

  const searchValue = normalizeSearch(searchStudent);
  const filteredPaths = paths.filter((path) => {
    const learner = learners.find((item) => item.learnerId === path.studentId);
    const identity = `${path.studentName} ${learner?.learnerEmail || ""}`
      .toLocaleLowerCase("vi");
    return (
      (!searchValue || identity.includes(searchValue)) &&
      matchesCreatedDate(path.createdAt, dateFilter, customFrom, customTo)
    );
  });

  return (
    <div className="space-y-5">
      {isTeacher && (
        <section className="rounded-[1.75rem] border border-blue-100 bg-gradient-to-br from-blue-50 to-violet-50 p-6 dark:border-blue-900/50 dark:from-blue-950/30 dark:to-violet-950/20">
          <div className="flex items-start gap-3">
            <div className="rounded-2xl bg-blue-600 p-3 text-white">
              <Sparkles className="h-5 w-5" />
            </div>
            <div>
              <p className="text-sm font-bold text-blue-600">AI cá nhân hóa</p>
              <h2 className="mt-1 text-xl font-black">
                Tạo lộ trình cho từng học sinh
              </h2>
              <p className="mt-1 text-sm text-slate-500">
                AI dùng đúng chiến lược của nhóm, mastery, lỗi sai và tài liệu
                trong phạm vi đã chọn. Kết quả luôn được lưu ở trạng thái bản nháp.
              </p>
            </div>
          </div>
          <div className="mt-5 grid gap-3 md:grid-cols-2 xl:grid-cols-4">
            <Field label={`Học sinh (${selectedStudentIds.length}/${learners.length})`}>
              <div className="max-h-44 overflow-y-auto rounded-xl border border-slate-200 bg-white p-3 dark:border-slate-700 dark:bg-slate-800">
                <label className="flex items-center gap-2 border-b border-slate-100 pb-2 text-sm font-black dark:border-slate-700">
                  <input
                    type="checkbox"
                    checked={
                      learners.length > 0 &&
                      selectedStudentIds.length === learners.length
                    }
                    onChange={(event) =>
                      setSelectedStudentIds(
                        event.target.checked
                          ? learners.map((item) => item.learnerId)
                          : [],
                      )
                    }
                    className="h-4 w-4 rounded"
                  />
                  Chọn tất cả học sinh
                </label>
                {!learners.length && (
                  <p className="pt-2 text-sm text-slate-500">Chưa có học sinh</p>
                )}
                {learners.map((item) => (
                  <label
                    key={item.learnerId}
                    className="mt-2 flex items-center gap-2 text-sm font-semibold"
                  >
                    <input
                      type="checkbox"
                      checked={selectedStudentIds.includes(item.learnerId)}
                      onChange={(event) =>
                        setSelectedStudentIds((current) =>
                          event.target.checked
                            ? [...current, item.learnerId]
                            : current.filter((id) => id !== item.learnerId),
                        )
                      }
                      className="h-4 w-4 rounded"
                    />
                    {item.learnerName}
                  </label>
                ))}
              </div>
            </Field>
            <Field label="Phạm vi">
              <select
                value={scopeType}
                onChange={(event) =>
                  setScopeType(event.target.value as "MODULE" | "COURSE")
                }
                className={INPUT}
              >
                <option value="COURSE">Toàn bộ course</option>
                <option value="MODULE">Một module</option>
              </select>
            </Field>
            {scopeType === "MODULE" ? (
              <Field label="Module">
                <select
                  value={scopeId}
                  onChange={(event) => setScopeId(Number(event.target.value))}
                  className={INPUT}
                >
                  {modules.map((module) => (
                    <option key={module.id} value={module.id}>
                      {module.title}
                    </option>
                  ))}
                </select>
              </Field>
            ) : (
              <div className="rounded-xl border border-dashed border-blue-200 p-3 text-xs font-semibold text-slate-500">
                Nhóm xuất sắc sẽ phân tích toàn bộ tài liệu; trên 40 chunk sẽ
                summarize phân tầng rồi quay lại chunk gốc.
              </div>
            )}
            <Field label="Hạn hoàn thành">
              <input
                type="datetime-local"
                value={dueAt}
                onChange={(event) => setDueAt(event.target.value)}
                className={INPUT}
              />
            </Field>
          </div>
          <div className="mt-4 flex flex-wrap items-center gap-4 rounded-2xl border border-blue-100 bg-white/70 p-4 dark:border-blue-900/50 dark:bg-slate-900/60">
            <label className="flex items-center gap-2 text-sm font-black">
              <input
                type="checkbox"
                checked={autoRegenerate}
                onChange={(event) => setAutoRegenerate(event.target.checked)}
                className="h-4 w-4 rounded"
              />
              Tự tạo bản nháp chu kỳ tiếp theo
            </label>
            {autoRegenerate && (
              <label className="flex items-center gap-2 text-sm font-bold">
                Sau mỗi
                <input
                  type="number"
                  min={1}
                  max={365}
                  value={regenerationIntervalDays}
                  onChange={(event) =>
                    setRegenerationIntervalDays(Number(event.target.value))
                  }
                  className="w-20 rounded-lg border border-slate-200 px-2 py-1.5 dark:border-slate-700 dark:bg-slate-800"
                />
                ngày
              </label>
            )}
            <p className="text-xs font-semibold text-slate-500">
              Đến hạn, hệ thống ghi nhận hoàn thành/chưa hoàn thành và tạo DRAFT
              mới bằng mastery cùng phân nhóm mới nhất.
            </p>
          </div>
          <button
            type="button"
            disabled={working || !learners.length}
            onClick={() => void generate()}
            className="mt-5 inline-flex items-center gap-2 rounded-xl bg-blue-600 px-5 py-3 text-sm font-black text-white disabled:opacity-50"
          >
            <Rocket className="h-4 w-4" />
            {working ? "AI đang phân tích..." : "Tạo bản nháp lộ trình"}
          </button>
        </section>
      )}

      {isTeacher && (
        <section className="rounded-2xl border border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-slate-900">
          <div className="grid gap-3 lg:grid-cols-[1fr_190px_auto]">
            <label className="relative">
              <Search className="absolute left-3 top-3 h-4 w-4 text-slate-400" />
              <input
                value={searchStudent}
                onChange={(event) => setSearchStudent(event.target.value)}
                placeholder="Tất cả học sinh hoặc tìm theo tên/email"
                className={`${INPUT} pl-9`}
              />
            </label>
            <select
              value={dateFilter}
              onChange={(event) =>
                setDateFilter(event.target.value as DateFilter)
              }
              className={INPUT}
            >
              <option value="ALL">Tất cả thời gian</option>
              <option value="TODAY">Hôm nay</option>
              <option value="WEEK">Tuần này</option>
              <option value="MONTH">Tháng này</option>
              <option value="CUSTOM">Tùy chọn</option>
            </select>
            <div className="flex items-center gap-2 text-xs font-bold text-slate-500">
              <CalendarDays className="h-4 w-4" />
              {filteredPaths.length}/{paths.length} lộ trình
            </div>
          </div>
          {dateFilter === "CUSTOM" && (
            <div className="mt-3 grid gap-3 sm:grid-cols-2">
              <Field label="Từ ngày">
                <input
                  type="date"
                  value={customFrom}
                  onChange={(event) => setCustomFrom(event.target.value)}
                  className={INPUT}
                />
              </Field>
              <Field label="Đến ngày">
                <input
                  type="date"
                  value={customTo}
                  onChange={(event) => setCustomTo(event.target.value)}
                  className={INPUT}
                />
              </Field>
            </div>
          )}
        </section>
      )}

      <div className="grid gap-5 xl:grid-cols-[0.72fr_1.28fr]">
        <section className="rounded-[1.75rem] border border-slate-200 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900">
          <div className="flex items-center justify-between">
            <div>
              <p className="text-sm font-bold text-blue-600">Lịch sử</p>
              <h3 className="mt-1 text-lg font-black">Các lộ trình</h3>
            </div>
            <button
              type="button"
              onClick={() => void load()}
              className="rounded-xl border border-slate-200 p-2 dark:border-slate-700"
            >
              <RefreshCcw className="h-4 w-4" />
            </button>
          </div>
          {!filteredPaths.length ? (
            <div className="py-14 text-center text-sm font-semibold text-slate-500">
              Chưa có lộ trình nào.
            </div>
          ) : (
            <div className="mt-4 max-h-[820px] space-y-3 overflow-y-auto">
              {filteredPaths.map((path) => (
                <button
                  key={path.id}
                  type="button"
                  onClick={() => selectPath(path)}
                  className={`w-full rounded-2xl border p-4 text-left ${
                    selectedId === path.id
                      ? "border-blue-500 bg-blue-50/60 dark:bg-blue-950/20"
                      : "border-slate-200 dark:border-slate-700"
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <Status status={path.status} />
                    <span className="text-xs font-bold text-slate-400">
                      #{path.id}
                    </span>
                  </div>
                  <p className="mt-3 font-black">{path.title}</p>
                  {isTeacher && (
                    <p className="mt-1 text-xs font-semibold text-slate-500">
                      {path.studentName} · {path.classification}
                    </p>
                  )}
                  {isTeacher && path.assessments?.length > 0 && (
                    <p className="mt-2 text-xs font-black text-blue-600">
                      {path.assessments
                        .map((assessment) =>
                          assessment.percentage == null
                            ? `${assessment.type === "ESSAY" ? "Tự luận" : "Quiz"}: ${assessment.attemptStatus === "NOT_STARTED" ? "chưa làm" : assessment.attemptStatus}`
                            : `${assessment.type === "ESSAY" ? "Tự luận" : "Quiz"}: ${assessment.percentage.toFixed(1)}%`,
                        )
                        .join(" · ")}
                    </p>
                  )}
                  <div className="mt-3 h-2 overflow-hidden rounded-full bg-slate-100">
                    <div
                      className="h-full rounded-full bg-blue-600"
                      style={{
                        width: `${
                          path.totalActivities
                            ? (path.completedActivities / path.totalActivities) * 100
                            : 0
                        }%`,
                      }}
                    />
                  </div>
                  <p className="mt-2 text-xs font-bold text-slate-500">
                    {path.completedActivities}/{path.totalActivities} hoạt động ·{" "}
                    {path.scopeTitle}
                  </p>
                  <p className="mt-1 text-xs font-semibold text-slate-400">
                    Tạo lúc {new Date(path.createdAt).toLocaleString("vi-VN")}
                  </p>
                </button>
              ))}
            </div>
          )}
        </section>

        {draft ? (
          <section className="rounded-[1.75rem] border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <Status status={draft.status} />
                <h2 className="mt-3 text-2xl font-black">{draft.title}</h2>
                <p className="mt-1 text-sm font-semibold text-slate-500">
                  {draft.scopeType} · {draft.scopeTitle} · {draft.classification}
                </p>
                <p className="mt-1 text-xs font-semibold text-slate-400">
                  Tạo lúc {new Date(draft.createdAt).toLocaleString("vi-VN")}
                </p>
              </div>
              {isTeacher && draft.status === "DRAFT" && (
                <div className="flex gap-2">
                  <button
                    type="button"
                    disabled={working}
                    onClick={() => void deletePath()}
                    className="inline-flex items-center gap-2 rounded-xl border border-rose-200 px-4 py-2 text-sm font-black text-rose-700"
                  >
                    <Trash2 className="h-4 w-4" /> Xóa bản nháp
                  </button>
                  <button
                    type="button"
                    disabled={working}
                    onClick={() => void save()}
                    className="inline-flex items-center gap-2 rounded-xl border border-blue-200 px-4 py-2 text-sm font-black text-blue-700"
                  >
                    <Save className="h-4 w-4" /> Lưu chỉnh sửa
                  </button>
                  <button
                    type="button"
                    disabled={working}
                    onClick={() => void publish()}
                    className="inline-flex items-center gap-2 rounded-xl bg-blue-600 px-4 py-2 text-sm font-black text-white"
                  >
                    <Send className="h-4 w-4" /> Giao học sinh
                  </button>
                </div>
              )}
            </div>

            {isTeacher && draft.assessments?.length > 0 && (
              <div className="mt-5 grid gap-3 sm:grid-cols-2">
                {draft.assessments.map((assessment) => (
                  <div
                    key={assessment.assessmentId}
                    className={`rounded-2xl border p-4 ${
                      assessment.type === "ESSAY"
                        ? "border-violet-200 bg-violet-50/60"
                        : "border-blue-200 bg-blue-50/60"
                    }`}
                  >
                    <p className="text-xs font-black uppercase text-slate-500">
                      {assessment.type === "ESSAY" ? "Tự luận" : "Quiz"}
                    </p>
                    <p className="mt-1 text-xl font-black">
                      {assessment.percentage == null
                        ? assessment.attemptStatus === "NOT_STARTED"
                          ? "Chưa làm"
                          : assessment.attemptStatus
                        : `${assessment.percentage.toFixed(1)}%`}
                    </p>
                    {assessment.type === "ESSAY" &&
                      assessment.attemptStatus !== "NOT_STARTED" &&
                      assessment.percentage == null && (
                        <p className="mt-1 text-xs font-black text-violet-700">
                          Học sinh đã nộp — đang chờ giáo viên chấm
                        </p>
                      )}
                  </div>
                ))}
              </div>
            )}

            {isTeacher && draft.status === "DRAFT" ? (
              <div className="mt-5 space-y-4">
                <Field label="Tên lộ trình">
                  <input
                    value={draft.title}
                    onChange={(event) =>
                      setDraft({ ...draft, title: event.target.value })
                    }
                    className={INPUT}
                  />
                </Field>
                <Field label="Lý do đề xuất">
                  <textarea
                    rows={3}
                    value={draft.rationale}
                    onChange={(event) =>
                      setDraft({ ...draft, rationale: event.target.value })
                    }
                    className={`${INPUT} resize-y`}
                  />
                </Field>
                <div className="grid gap-3 sm:grid-cols-2">
                  <Field label="Mastery mục tiêu (%)">
                    <input
                      type="number"
                      min={0}
                      max={100}
                      value={draft.targetMastery}
                      onChange={(event) =>
                        setDraft({
                          ...draft,
                          targetMastery: Number(event.target.value),
                        })
                      }
                      className={INPUT}
                    />
                  </Field>
                  <Field label="Hạn hoàn thành">
                    <input
                      type="datetime-local"
                      value={toLocalInput(draft.dueAt)}
                      onChange={(event) =>
                        setDraft({ ...draft, dueAt: event.target.value || null })
                      }
                      className={INPUT}
                    />
                  </Field>
                </div>
                <div className="rounded-2xl border border-slate-200 p-4 dark:border-slate-700">
                  <label className="flex items-center gap-2 text-sm font-black">
                    <input
                      type="checkbox"
                      checked={draft.autoRegenerate}
                      onChange={(event) =>
                        setDraft({
                          ...draft,
                          autoRegenerate: event.target.checked,
                          regenerationIntervalDays:
                            event.target.checked &&
                            !draft.regenerationIntervalDays
                              ? 2
                              : draft.regenerationIntervalDays,
                        })
                      }
                      className="h-4 w-4 rounded"
                    />
                    Tự tạo bản nháp chu kỳ tiếp theo
                  </label>
                  {draft.autoRegenerate && (
                    <label className="mt-3 block text-xs font-bold text-slate-500">
                      Chu kỳ (ngày)
                      <input
                        type="number"
                        min={1}
                        max={365}
                        value={draft.regenerationIntervalDays || 2}
                        onChange={(event) =>
                          setDraft({
                            ...draft,
                            regenerationIntervalDays: Number(event.target.value),
                          })
                        }
                        className={`${INPUT} mt-1`}
                      />
                    </label>
                  )}
                </div>
              </div>
            ) : (
              <p className="mt-4 rounded-2xl bg-slate-50 p-4 text-sm leading-6 text-slate-600 dark:bg-slate-800">
                {draft.rationale}
              </p>
            )}

            <div className="mt-5 grid gap-3 sm:grid-cols-3">
              <Metric label="Ôn tập" value={`${draft.reviewRatio}%`} />
              <Metric label="Tiêu chuẩn" value={`${draft.standardRatio}%`} />
              <Metric label="Thử thách" value={`${draft.challengeRatio}%`} />
            </div>

            <div className="mt-5 rounded-2xl border border-violet-100 bg-violet-50/60 p-4 dark:border-violet-900/50 dark:bg-violet-950/20">
              <div className="flex items-center gap-2">
                <Target className="h-4 w-4 text-violet-600" />
                <h3 className="font-black">Skill mục tiêu</h3>
              </div>
              <div className="mt-3 space-y-2">
                {draft.targetSkills.map((skill) => (
                  <div key={skill.skillId} className="rounded-xl bg-white p-3 dark:bg-slate-900">
                    <div className="flex justify-between text-sm font-black">
                      <span>{skill.skillName}</span>
                      <span>
                        {skill.currentMastery.toFixed(0)}% →{" "}
                        {skill.targetMastery.toFixed(0)}%
                      </span>
                    </div>
                    <p className="mt-1 text-xs text-slate-500">{skill.reason}</p>
                  </div>
                ))}
              </div>
            </div>

            <div className="mt-6 space-y-4">
              {draft.activities.map((activity) => (
                <article
                  key={activity.id}
                  className="rounded-2xl border border-slate-200 p-4 dark:border-slate-700"
                >
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className="rounded-full bg-blue-50 px-3 py-1 text-xs font-black text-blue-700">
                      Chặng {activity.position} · {activity.type}
                    </span>
                    {!isTeacher &&
                      !activity.completed &&
                      draft.status !== "EXPIRED" &&
                      draft.status !== "COMPLETED" && (
                        <button
                          type="button"
                          disabled={working}
                          onClick={() =>
                            void completeActivity(draft.id, activity.id)
                          }
                          className="inline-flex items-center gap-2 rounded-xl bg-emerald-600 px-3 py-2 text-xs font-black text-white"
                        >
                          <CheckCircle2 className="h-4 w-4" /> Hoàn thành
                        </button>
                      )}
                    {activity.completed && (
                      <span className="inline-flex items-center gap-1 text-xs font-black text-emerald-600">
                        <CheckCircle2 className="h-4 w-4" /> Đã hoàn thành
                      </span>
                    )}
                  </div>
                  {isTeacher && draft.status === "DRAFT" ? (
                    <div className="mt-4 space-y-3">
                      <select
                        value={activity.type}
                        onChange={(event) =>
                          updateActivity(activity.id, {
                            type: event.target.value as LearningPathActivity["type"],
                          })
                        }
                        className={INPUT}
                      >
                        <option value="REVIEW">Ôn tập</option>
                        <option value="STANDARD">Tiêu chuẩn</option>
                        <option value="CHALLENGE">Thử thách</option>
                      </select>
                      <input
                        value={activity.title}
                        onChange={(event) =>
                          updateActivity(activity.id, {
                            title: event.target.value,
                          })
                        }
                        className={INPUT}
                      />
                      <textarea
                        rows={2}
                        value={activity.objective}
                        onChange={(event) =>
                          updateActivity(activity.id, {
                            objective: event.target.value,
                          })
                        }
                        className={`${INPUT} resize-y`}
                      />
                      <textarea
                        rows={4}
                        value={activity.instructions}
                        onChange={(event) =>
                          updateActivity(activity.id, {
                            instructions: event.target.value,
                          })
                        }
                        className={`${INPUT} resize-y`}
                      />
                      <textarea
                        rows={2}
                        value={activity.completionCriteria}
                        onChange={(event) =>
                          updateActivity(activity.id, {
                            completionCriteria: event.target.value,
                          })
                        }
                        className={`${INPUT} resize-y`}
                      />
                    </div>
                  ) : (
                    <div className="mt-4">
                      <h3 className="text-lg font-black">{activity.title}</h3>
                      <p className="mt-2 text-sm font-semibold text-slate-600 dark:text-slate-300">
                        {activity.objective}
                      </p>
                      <p className="mt-4 text-xs font-black uppercase tracking-wide text-blue-600">
                        Nội dung bài học
                      </p>
                      <LessonContent value={activity.instructions} />
                      <p className="mt-3 rounded-xl bg-slate-50 p-3 text-xs font-bold text-slate-500 dark:bg-slate-800">
                        Hoàn thành khi: {activity.completionCriteria}
                      </p>
                    </div>
                  )}
                  <div className="mt-4 flex flex-wrap gap-2">
                    {activity.skillNames.map((name) => (
                      <span
                        key={name}
                        className="rounded-full bg-violet-50 px-2.5 py-1 text-xs font-bold text-violet-700"
                      >
                        {name}
                      </span>
                    ))}
                  </div>
                  <p className="mt-3 text-xs font-semibold text-slate-400">
                    Nguồn:{" "}
                    {activity.sources
                      .map(
                        (source) =>
                          `${source.documentTitle} · chunk ${source.chunkId}`,
                      )
                      .join(", ")}
                  </p>
                  {!!activity.sources.length && (
                    <div className="mt-3 flex flex-wrap gap-2">
                      {Array.from(
                        new Map(
                          activity.sources.map((source) => [
                            source.documentId,
                            source,
                          ]),
                        ).values(),
                      ).map((source) => (
                        <button
                          key={source.documentId}
                          type="button"
                          onClick={() =>
                            void openOriginalDocument(
                              source.documentId,
                              source.documentTitle,
                            )
                          }
                          className="inline-flex items-center gap-2 rounded-xl border border-blue-200 bg-blue-50 px-3 py-2 text-xs font-black text-blue-700"
                        >
                          <ExternalLink className="h-4 w-4" />
                          Mở file gốc: {source.documentTitle}
                        </button>
                      ))}
                    </div>
                  )}
                </article>
              ))}
            </div>

            <div className="mt-5 grid gap-3 sm:grid-cols-2">
              {draft.finalQuizEnabled && (
                <Assessment
                  icon={<FileQuestion className="h-5 w-5 text-blue-600" />}
                  title="Quiz cuối lộ trình"
                  count={draft.finalQuizQuestionCount}
                  assessment={draft.assessments?.find(
                    (item) => item.type === "MULTIPLE_CHOICE",
                  )}
                  isTeacher={isTeacher}
                  onOpen={() => {
                    const assessment = draft.assessments?.find(
                      (item) => item.type === "MULTIPLE_CHOICE",
                    );
                    if (isTeacher && assessment) {
                      setOpenedAssessment({
                        id: assessment.assessmentId,
                        type: assessment.type,
                      });
                    } else {
                      onOpenAssessments?.(draft.studentId);
                    }
                  }}
                  onReset={resetAssessment}
                />
              )}
              {draft.finalEssayEnabled && (
                <Assessment
                  icon={<FilePenLine className="h-5 w-5 text-violet-600" />}
                  title="Tự luận cuối lộ trình"
                  count={draft.finalEssayQuestionCount}
                  assessment={draft.assessments?.find(
                    (item) => item.type === "ESSAY",
                  )}
                  isTeacher={isTeacher}
                  onOpen={() => {
                    const assessment = draft.assessments?.find(
                      (item) => item.type === "ESSAY",
                    );
                    if (isTeacher && assessment) {
                      setOpenedAssessment({
                        id: assessment.assessmentId,
                        type: assessment.type,
                      });
                    } else {
                      onOpenAssessments?.(draft.studentId);
                    }
                  }}
                  onReset={resetAssessment}
                />
              )}
            </div>
            {draft.dueAt && (
              <p className="mt-4 inline-flex items-center gap-2 text-sm font-bold text-slate-500">
                <Clock3 className="h-4 w-4" /> Hạn hoàn thành:{" "}
                {new Date(draft.dueAt).toLocaleString()}
              </p>
            )}
            {draft.previousPathId && (
              <p className="mt-3 text-xs font-bold text-slate-500">
                Được tạo từ chu kỳ trước: #{draft.previousPathId}
              </p>
            )}
            {draft.nextPathGeneratedAt && (
              <p className="mt-2 text-xs font-bold text-emerald-600">
                Đã tạo bản nháp chu kỳ tiếp theo lúc{" "}
                {new Date(draft.nextPathGeneratedAt).toLocaleString()}
              </p>
            )}
            {draft.regenerationError && (
              <p className="mt-3 rounded-xl bg-rose-50 p-3 text-xs font-bold text-rose-700">
                Tạo chu kỳ tiếp theo thất bại: {draft.regenerationError}
              </p>
            )}
          </section>
        ) : (
          <section className="flex min-h-96 items-center justify-center rounded-[1.75rem] border border-dashed border-slate-300 bg-white p-8 text-center dark:border-slate-700 dark:bg-slate-900">
            <div>
              <BookOpenCheck className="mx-auto h-12 w-12 text-slate-300" />
              <p className="mt-4 font-black">Chọn một lộ trình để xem chi tiết.</p>
            </div>
          </section>
        )}
      </div>
      {isTeacher && openedAssessment && (
        <div className="fixed inset-0 z-[10000] overflow-y-auto bg-slate-950/70 p-4">
          <div className="mx-auto my-8 max-w-6xl rounded-3xl bg-white p-5 dark:bg-slate-950">
            <div className="mb-4 flex items-center justify-between">
              <div>
                <p className="text-sm font-black text-blue-600">
                  Đánh giá thuộc lộ trình #{draft?.id}
                </p>
                <h2 className="text-xl font-black">
                  {openedAssessment.type === "ESSAY"
                    ? "Tự luận: chỉnh sửa, chấm điểm và cho làm lại"
                    : "Quiz: chỉnh sửa, xem điểm và cho làm lại"}
                </h2>
              </div>
              <button
                type="button"
                onClick={() => setOpenedAssessment(null)}
                className="rounded-xl border p-2"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            {openedAssessment.type === "ESSAY" ? (
              <CourseEssayPanel
                courseId={courseId}
                isTeacher
                embedded
                onlyAssessmentId={openedAssessment.id}
              />
            ) : (
              <CourseQuizPanel
                courseId={courseId}
                isTeacher
                embedded
                onlyAssessmentId={openedAssessment.id}
                initialAssignedStudentId={draft?.studentId}
              />
            )}
          </div>
        </div>
      )}
    </div>
  );
}

function clonePath(path: LearningPath): LearningPath {
  return {
    ...path,
    targetSkills: path.targetSkills.map((skill) => ({ ...skill })),
    activities: path.activities.map((activity) => ({
      ...activity,
      skillIds: [...activity.skillIds],
      skillNames: [...activity.skillNames],
      sources: activity.sources.map((source) => ({ ...source })),
    })),
    assessments: (path.assessments || []).map((assessment) => ({
      ...assessment,
    })),
  };
}

function toLocalInput(value?: string | null) {
  return value ? value.slice(0, 16) : "";
}

function LessonContent({ value }: { value: string }) {
  const headings = new Set(["LÝ THUYẾT", "VÍ DỤ MINH HỌA"]);
  const blocks = value
    .split(/\n\s*\n|\r?\n(?=LÝ THUYẾT|VÍ DỤ MINH HỌA)/i)
    .map((block) => block.trim())
    .filter(Boolean);

  return (
    <div className="mt-3 space-y-3">
      {blocks.map((block, index) => {
        const lines = block.split(/\r?\n/);
        const possibleHeading = lines[0].trim().toUpperCase();
        const hasHeading = headings.has(possibleHeading);
        return (
          <section
            key={`${possibleHeading}-${index}`}
            className="rounded-xl border border-slate-200 bg-slate-50/70 p-4 dark:border-slate-700 dark:bg-slate-800/70"
          >
            {hasHeading && (
              <h4 className="mb-2 text-sm font-black text-blue-700 dark:text-blue-300">
                {possibleHeading}
              </h4>
            )}
            <p className="whitespace-pre-line text-sm leading-7 text-slate-700 dark:text-slate-300">
              {(hasHeading ? lines.slice(1) : lines).join("\n")}
            </p>
          </section>
        );
      })}
    </div>
  );
}

async function openOriginalDocument(documentId: number, title: string) {
  const previewWindow = window.open("", "_blank");
  try {
    const { data } = await documentApi.getDocumentFile(documentId);
    const url = URL.createObjectURL(data);
    if (previewWindow) {
      previewWindow.opener = null;
      previewWindow.document.title = title;
      previewWindow.location.href = url;
    } else {
      const link = document.createElement("a");
      link.href = url;
      link.target = "_blank";
      link.rel = "noopener noreferrer";
      link.click();
    }
    window.setTimeout(() => URL.revokeObjectURL(url), 60_000);
  } catch (error) {
    previewWindow?.close();
    toast.error(getLearningErrorMessage(error, "Không thể mở file gốc."));
  }
}

function Field({
  label,
  children,
}: {
  label: string;
  children: ReactNode;
}) {
  return (
    <label className="block">
      <span className="mb-2 block text-sm font-bold">{label}</span>
      {children}
    </label>
  );
}

function Status({ status }: { status: LearningPath["status"] }) {
  const style: Record<LearningPath["status"], string> = {
    DRAFT: "bg-amber-50 text-amber-700",
    PUBLISHED: "bg-blue-50 text-blue-700",
    IN_PROGRESS: "bg-violet-50 text-violet-700",
    COMPLETED: "bg-emerald-50 text-emerald-700",
    EXPIRED: "bg-rose-50 text-rose-700",
  };
  return (
    <span className={`rounded-full px-3 py-1 text-xs font-black ${style[status]}`}>
      {status}
    </span>
  );
}

function Metric({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-2xl bg-slate-50 p-4 text-center dark:bg-slate-800">
      <p className="text-lg font-black">{value}</p>
      <p className="text-xs font-bold text-slate-500">{label}</p>
    </div>
  );
}

function Assessment({
  icon,
  title,
  count,
  assessment,
  isTeacher,
  onOpen,
  onReset,
}: {
  icon: ReactNode;
  title: string;
  count: number;
  assessment?: LearningPath["assessments"][number];
  isTeacher: boolean;
  onOpen?: () => void;
  onReset: (assessmentId: number) => Promise<void>;
}) {
  const className =
    "flex w-full items-center gap-3 rounded-2xl border border-slate-200 p-4 text-left dark:border-slate-700";
  const content = (
    <>
      {icon}
      <div className="flex-1">
        <p className="font-black">{title}</p>
        <p className="text-xs font-semibold text-slate-500">
          {count} câu
        </p>
        {assessment && (
          <p className="mt-1 text-xs font-black text-blue-600">
            {assessment.percentage == null
              ? assessment.attemptStatus === "NOT_STARTED"
                ? "Chưa làm"
                : assessment.attemptStatus
              : `Điểm: ${assessment.percentage.toFixed(1)}%`}
          </p>
        )}
      </div>
    </>
  );
  if (isTeacher) {
    return (
      <div className={`${className} flex-wrap`}>
        {content}
        {assessment?.canReset && (
          <button
            type="button"
            onClick={() => void onReset(assessment.assessmentId)}
            className="rounded-lg border border-amber-200 px-3 py-2 text-xs font-black text-amber-700"
          >
            Cho làm lại
          </button>
        )}
        {assessment && (
          <button
            type="button"
            onClick={onOpen}
            className="rounded-lg bg-blue-600 px-3 py-2 text-xs font-black text-white"
          >
            {assessment.editable
              ? "Chỉnh sửa nội dung"
              : assessment.type === "ESSAY"
                ? "Xem bài và chấm"
                : "Xem điểm"}
          </button>
        )}
        {assessment?.type === "ESSAY" &&
          assessment.attemptStatus !== "NOT_STARTED" && (
            <span className="text-xs font-black text-violet-600">
              Mở bài tự luận để chấm
            </span>
          )}
      </div>
    );
  }
  if (onOpen) {
    return (
      <button
        type="button"
        onClick={onOpen}
        className={`${className} transition hover:border-blue-400 hover:bg-blue-50/50 dark:hover:bg-blue-950/20`}
      >
        {content}
      </button>
    );
  }
  return (
    <div className={className}>{content}</div>
  );
}
