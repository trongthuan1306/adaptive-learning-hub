import {
  useCallback,
  useEffect,
  useMemo,
  useState,
  type FormEvent,
  type ReactNode,
} from "react";
import {
  AlertCircle,
  BrainCircuit,
  CheckCircle2,
  Eye,
  Gauge,
  GraduationCap,
  RefreshCcw,
  Save,
  Sparkles,
  Target,
  Users,
} from "lucide-react";
import { toast } from "sonner";
import {
  getLearningErrorMessage,
  learningApi,
  type CourseClassificationOverview,
  type CourseLearningStrategy,
  type StudentClassification,
} from "../../services/learningApi";

type StrategyGroup = Exclude<StudentClassification, "UNASSESSED">;

type Props = {
  courseId: number;
  onViewStudent?: (studentId: number) => void;
};

const GROUP_ORDER: StudentClassification[] = [
  "NEEDS_SUPPORT",
  "AVERAGE",
  "ADVANCED",
  "UNASSESSED",
];

const GROUP_STYLE: Record<
  StudentClassification,
  { accent: string; background: string; icon: typeof Target }
> = {
  NEEDS_SUPPORT: {
    accent: "text-rose-600",
    background: "bg-rose-50 dark:bg-rose-950/20",
    icon: AlertCircle,
  },
  AVERAGE: {
    accent: "text-amber-600",
    background: "bg-amber-50 dark:bg-amber-950/20",
    icon: Gauge,
  },
  ADVANCED: {
    accent: "text-emerald-600",
    background: "bg-emerald-50 dark:bg-emerald-950/20",
    icon: Sparkles,
  },
  UNASSESSED: {
    accent: "text-slate-500",
    background: "bg-slate-100 dark:bg-slate-800",
    icon: Users,
  },
};

const INPUT_CLASS =
  "w-full rounded-xl border border-slate-200 bg-white px-3 py-2.5 text-sm outline-none transition focus:border-blue-500 focus:ring-4 focus:ring-blue-500/10 dark:border-slate-700 dark:bg-slate-800";

export function CourseLearningStrategiesPanel({
  courseId,
  onViewStudent,
}: Props) {
  const [strategies, setStrategies] = useState<CourseLearningStrategy[]>([]);
  const [overview, setOverview] = useState<CourseClassificationOverview | null>(null);
  const [selectedGroup, setSelectedGroup] =
    useState<StudentClassification>("NEEDS_SUPPORT");
  const [draft, setDraft] = useState<CourseLearningStrategy | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      // Load strategies first because this call backfills the three defaults
      // for existing courses before the group overview reads their names.
      const { data: strategyData } =
        await learningApi.getLearningStrategies(courseId);
      const { data: overviewData } =
        await learningApi.getClassificationGroups(courseId);
      setStrategies(strategyData);
      setOverview(overviewData);
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể tải chiến lược học tập."));
    } finally {
      setLoading(false);
    }
  }, [courseId]);

  useEffect(() => {
    void load();
  }, [load]);

  const selectedStrategy = useMemo(
    () => strategies.find((item) => item.classification === selectedGroup) ?? null,
    [selectedGroup, strategies],
  );
  const selectedOverview = useMemo(
    () => overview?.groups.find((item) => item.classification === selectedGroup) ?? null,
    [overview, selectedGroup],
  );

  useEffect(() => {
    setDraft(selectedStrategy ? { ...selectedStrategy } : null);
  }, [selectedStrategy]);

  const save = async (event: FormEvent) => {
    event.preventDefault();
    if (!draft || selectedGroup === "UNASSESSED") return;
    if (draft.reviewRatio + draft.challengeRatio > 100) {
      toast.error("Tỷ lệ ôn tập và thử thách không được vượt quá 100%.");
      return;
    }
    if (!draft.finalQuizEnabled && !draft.finalEssayEnabled) {
      toast.error("Phải chọn ít nhất một loại bài đánh giá cuối lộ trình.");
      return;
    }
    if (
      (draft.finalQuizEnabled && draft.finalQuizQuestionCount < 1) ||
      (draft.finalEssayEnabled && draft.finalEssayQuestionCount < 1)
    ) {
      toast.error("Số câu của bài đánh giá đang bật phải lớn hơn 0.");
      return;
    }
    setSaving(true);
    try {
      const { data } = await learningApi.updateLearningStrategy(
        courseId,
        selectedGroup as StrategyGroup,
        {
          displayName: draft.displayName,
          objective: draft.objective,
          teachingGuidance: draft.teachingGuidance,
          targetSkillCount: draft.targetSkillCount,
          activityCount: draft.activityCount,
          difficulty: draft.difficulty,
          reviewRatio: draft.reviewRatio,
          challengeRatio: draft.challengeRatio,
          masteryTarget: draft.masteryTarget,
          finalQuizEnabled: draft.finalQuizEnabled,
          finalQuizQuestionCount: draft.finalQuizQuestionCount,
          finalEssayEnabled: draft.finalEssayEnabled,
          finalEssayQuestionCount: draft.finalEssayQuestionCount,
          active: draft.active,
        },
      );
      setStrategies((current) =>
        current.map((item) => (item.classification === data.classification ? data : item)),
      );
      setOverview((current) =>
        current
          ? {
              ...current,
              groups: current.groups.map((group) =>
                group.classification === data.classification
                  ? { ...group, displayName: data.displayName }
                  : group,
              ),
            }
          : current,
      );
      toast.success("Đã lưu chiến lược cho nhóm.");
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể lưu chiến lược."));
    } finally {
      setSaving(false);
    }
  };

  if (loading) {
    return (
      <div className="grid gap-4 md:grid-cols-2">
        <div className="h-72 animate-pulse rounded-[1.75rem] bg-slate-200 dark:bg-slate-800" />
        <div className="h-72 animate-pulse rounded-[1.75rem] bg-slate-200 dark:bg-slate-800" />
      </div>
    );
  }

  return (
    <div className="space-y-5">
      <section className="rounded-[1.75rem] border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <p className="text-sm font-bold text-blue-600">Phân nhóm lớp học</p>
            <h2 className="mt-1 text-xl font-black">Chiến lược học tập theo nhóm</h2>
            <p className="mt-2 max-w-3xl text-sm text-slate-500">
              Teacher cấu hình định hướng cho ba nhóm. Các thiết lập này sẽ được
              dùng làm đầu vào cho AI khi tạo lộ trình ở giai đoạn sau.
            </p>
          </div>
          <button
            type="button"
            onClick={() => void load()}
            className="inline-flex items-center gap-2 rounded-xl border border-slate-200 px-4 py-2 text-sm font-bold hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800"
          >
            <RefreshCcw className="h-4 w-4" /> Làm mới
          </button>
        </div>

        <div className="mt-6 grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
          {GROUP_ORDER.map((classification) => {
            const group = overview?.groups.find(
              (item) => item.classification === classification,
            );
            const style = GROUP_STYLE[classification];
            const Icon = style.icon;
            const selected = selectedGroup === classification;
            return (
              <button
                key={classification}
                type="button"
                onClick={() => setSelectedGroup(classification)}
                className={`rounded-2xl border p-4 text-left transition ${
                  selected
                    ? "border-blue-500 ring-4 ring-blue-500/10"
                    : "border-slate-200 hover:border-blue-300 dark:border-slate-700"
                } ${style.background}`}
              >
                <div className="flex items-center justify-between">
                  <Icon className={`h-5 w-5 ${style.accent}`} />
                  <span className={`text-2xl font-black ${style.accent}`}>
                    {group?.memberCount ?? 0}
                  </span>
                </div>
                <p className="mt-3 font-black">
                  {group?.displayName ?? classification}
                </p>
                <p className="mt-1 text-xs font-semibold text-slate-500">
                  {classification === "UNASSESSED"
                    ? "Chưa đủ bằng chứng"
                    : "Đã được phân loại"}
                </p>
              </button>
            );
          })}
        </div>
      </section>

      <div className="grid gap-5 xl:grid-cols-[1.05fr_0.95fr]">
        {selectedGroup !== "UNASSESSED" && draft ? (
          <form
            onSubmit={save}
            className="rounded-[1.75rem] border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900"
          >
            <div className="flex items-start justify-between gap-4">
              <div>
                <p className="text-sm font-bold text-blue-600">Cấu hình nhóm</p>
                <h3 className="mt-1 text-xl font-black">{draft.displayName}</h3>
              </div>
              <label className="flex items-center gap-2 text-sm font-bold">
                <input
                  type="checkbox"
                  checked={draft.active}
                  onChange={(event) =>
                    setDraft({ ...draft, active: event.target.checked })
                  }
                  className="h-4 w-4 rounded"
                />
                Đang áp dụng
              </label>
            </div>

            <div className="mt-5 space-y-4">
              <Field label="Tên hiển thị">
                <input
                  required
                  maxLength={120}
                  value={draft.displayName}
                  onChange={(event) =>
                    setDraft({ ...draft, displayName: event.target.value })
                  }
                  className={INPUT_CLASS}
                />
              </Field>
              <Field label="Mục tiêu của nhóm">
                <textarea
                  required
                  rows={3}
                  value={draft.objective}
                  onChange={(event) =>
                    setDraft({ ...draft, objective: event.target.value })
                  }
                  className={`${INPUT_CLASS} resize-y`}
                />
              </Field>
              <Field label="Hướng dẫn giảng dạy cho AI">
                <textarea
                  required
                  rows={4}
                  value={draft.teachingGuidance}
                  onChange={(event) =>
                    setDraft({ ...draft, teachingGuidance: event.target.value })
                  }
                  className={`${INPUT_CLASS} resize-y`}
                />
              </Field>

              <div className="grid gap-3 sm:grid-cols-2">
                <NumberField
                  label="Số skill mục tiêu"
                  value={draft.targetSkillCount}
                  min={1}
                  max={20}
                  onChange={(value) => setDraft({ ...draft, targetSkillCount: value })}
                />
                <NumberField
                  label="Số hoạt động đề xuất"
                  value={draft.activityCount}
                  min={1}
                  max={30}
                  onChange={(value) => setDraft({ ...draft, activityCount: value })}
                />
                <Field label="Độ khó">
                  <select
                    value={draft.difficulty}
                    onChange={(event) =>
                      setDraft({
                        ...draft,
                        difficulty: event.target.value as CourseLearningStrategy["difficulty"],
                      })
                    }
                    className={INPUT_CLASS}
                  >
                    <option value="EASY">Dễ</option>
                    <option value="MEDIUM">Trung bình</option>
                    <option value="HARD">Khó</option>
                  </select>
                </Field>
                <NumberField
                  label="Mục tiêu mastery (%)"
                  value={draft.masteryTarget}
                  min={0}
                  max={100}
                  onChange={(value) => setDraft({ ...draft, masteryTarget: value })}
                />
                <NumberField
                  label="Tỷ lệ ôn tập (%)"
                  value={draft.reviewRatio}
                  min={0}
                  max={100}
                  onChange={(value) => setDraft({ ...draft, reviewRatio: value })}
                />
                <NumberField
                  label="Tỷ lệ thử thách (%)"
                  value={draft.challengeRatio}
                  min={0}
                  max={100}
                  onChange={(value) => setDraft({ ...draft, challengeRatio: value })}
                />
              </div>
              <div className="rounded-2xl border border-slate-200 p-4 dark:border-slate-700">
                <p className="text-sm font-black">Bài đánh giá cuối lộ trình</p>
                <p className="mt-1 text-xs font-semibold text-slate-500">
                  Chọn quiz, tự luận hoặc cả hai.
                </p>
                <div className="mt-4 grid gap-4 sm:grid-cols-2">
                  <AssessmentOption
                    label="Quiz trắc nghiệm"
                    checked={draft.finalQuizEnabled}
                    count={draft.finalQuizQuestionCount}
                    max={50}
                    onCheckedChange={(checked) =>
                      setDraft({
                        ...draft,
                        finalQuizEnabled: checked,
                        finalQuizQuestionCount:
                          checked && draft.finalQuizQuestionCount < 1
                            ? 5
                            : draft.finalQuizQuestionCount,
                      })
                    }
                    onCountChange={(value) =>
                      setDraft({ ...draft, finalQuizQuestionCount: value })
                    }
                  />
                  <AssessmentOption
                    label="Bài tự luận"
                    checked={draft.finalEssayEnabled}
                    count={draft.finalEssayQuestionCount}
                    max={20}
                    onCheckedChange={(checked) =>
                      setDraft({
                        ...draft,
                        finalEssayEnabled: checked,
                        finalEssayQuestionCount:
                          checked && draft.finalEssayQuestionCount < 1
                            ? 1
                            : draft.finalEssayQuestionCount,
                      })
                    }
                    onCountChange={(value) =>
                      setDraft({ ...draft, finalEssayQuestionCount: value })
                    }
                  />
                </div>
                {!draft.finalQuizEnabled && !draft.finalEssayEnabled && (
                  <p className="mt-3 text-xs font-bold text-rose-600">
                    Phải chọn ít nhất một loại bài đánh giá.
                  </p>
                )}
              </div>
              <p className="text-xs font-semibold text-slate-500">
                Phần nội dung tiêu chuẩn còn lại:{" "}
                {Math.max(0, 100 - draft.reviewRatio - draft.challengeRatio)}%
              </p>
            </div>

            <button
              type="submit"
              disabled={saving}
              className="mt-6 inline-flex w-full items-center justify-center gap-2 rounded-xl bg-blue-600 px-5 py-3 text-sm font-black text-white disabled:opacity-50"
            >
              <Save className="h-4 w-4" />
              {saving ? "Đang lưu..." : "Lưu chiến lược"}
            </button>
          </form>
        ) : (
          <section className="rounded-[1.75rem] border border-dashed border-slate-300 bg-white p-8 text-center dark:border-slate-700 dark:bg-slate-900">
            <BrainCircuit className="mx-auto h-12 w-12 text-slate-300" />
            <h3 className="mt-4 text-lg font-black">Nhóm chưa đủ dữ liệu</h3>
            <p className="mt-2 text-sm text-slate-500">
              Nhóm này không có chiến lược riêng. Học sinh cần hoàn thành đủ quiz,
              skill và số câu hỏi trước khi được đưa vào một trong ba nhóm chính.
            </p>
          </section>
        )}

        <section className="rounded-[1.75rem] border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
          <div className="flex items-center justify-between">
            <div>
              <p className="text-sm font-bold text-blue-600">Thành viên nhóm</p>
              <h3 className="mt-1 text-xl font-black">
                {selectedOverview?.displayName ?? selectedGroup}
              </h3>
            </div>
            <span className="rounded-full bg-blue-50 px-3 py-1 text-sm font-black text-blue-700">
              {selectedOverview?.memberCount ?? 0}
            </span>
          </div>

          {!selectedOverview?.members.length ? (
            <div className="py-14 text-center">
              <GraduationCap className="mx-auto h-10 w-10 text-slate-300" />
              <p className="mt-3 text-sm font-bold text-slate-500">
                Chưa có học sinh trong nhóm này.
              </p>
            </div>
          ) : (
            <div className="mt-5 max-h-[760px] space-y-3 overflow-y-auto pr-1">
              {selectedOverview.members.map((member) => (
                <article
                  key={member.studentId}
                  className="rounded-2xl border border-slate-100 p-4 dark:border-slate-800"
                >
                  <div className="flex items-start gap-3">
                    <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-blue-100 font-black text-blue-700">
                      {member.studentName.slice(0, 1).toUpperCase()}
                    </div>
                    <div className="min-w-0 flex-1">
                      <p className="truncate font-black">{member.studentName}</p>
                      <p className="truncate text-xs text-slate-500">
                        {member.studentEmail}
                      </p>
                    </div>
                    {onViewStudent && (
                      <button
                        type="button"
                        onClick={() => onViewStudent(member.studentId)}
                        className="rounded-lg p-2 text-blue-600 hover:bg-blue-50 dark:hover:bg-blue-950/30"
                        title="Xem tiến độ chi tiết"
                      >
                        <Eye className="h-4 w-4" />
                      </button>
                    )}
                  </div>
                  {member.overallScore == null ? (
                    <p className="mt-3 rounded-xl bg-slate-50 p-3 text-xs font-semibold text-slate-500 dark:bg-slate-800">
                      Chưa có điểm phân loại.
                    </p>
                  ) : (
                    <div className="mt-4 grid grid-cols-4 gap-2 text-center">
                      <Metric label="Tổng" value={member.overallScore} />
                      <Metric label="Skill" value={member.masteryAverage} />
                      <Metric label="Quiz" value={member.recentQuizAverage} />
                      <Metric label="Lesson" value={member.lessonCompletionPercentage} />
                    </div>
                  )}
                  <p className="mt-3 flex items-center gap-1 text-xs font-semibold text-slate-500">
                    <CheckCircle2 className="h-3.5 w-3.5 text-emerald-500" />
                    {member.completedQuizCount} quiz · {member.assessedSkillCount} skill ·{" "}
                    {member.answeredQuestionCount} câu trả lời
                  </p>
                </article>
              ))}
            </div>
          )}
        </section>
      </div>
    </div>
  );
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

function NumberField({
  label,
  value,
  min,
  max,
  onChange,
}: {
  label: string;
  value: number;
  min: number;
  max: number;
  onChange: (value: number) => void;
}) {
  return (
    <Field label={label}>
      <input
        required
        type="number"
        min={min}
        max={max}
        value={value}
        onChange={(event) => onChange(Number(event.target.value))}
        className={INPUT_CLASS}
      />
    </Field>
  );
}

function AssessmentOption({
  label,
  checked,
  count,
  max,
  onCheckedChange,
  onCountChange,
}: {
  label: string;
  checked: boolean;
  count: number;
  max: number;
  onCheckedChange: (checked: boolean) => void;
  onCountChange: (count: number) => void;
}) {
  return (
    <div
      className={`rounded-xl border p-3 ${
        checked
          ? "border-blue-300 bg-blue-50/70 dark:border-blue-800 dark:bg-blue-950/20"
          : "border-slate-200 opacity-70 dark:border-slate-700"
      }`}
    >
      <label className="flex items-center gap-2 text-sm font-bold">
        <input
          type="checkbox"
          checked={checked}
          onChange={(event) => onCheckedChange(event.target.checked)}
          className="h-4 w-4 rounded"
        />
        {label}
      </label>
      <label className="mt-3 block">
        <span className="mb-1 block text-xs font-semibold text-slate-500">
          Số câu
        </span>
        <input
          required={checked}
          disabled={!checked}
          type="number"
          min={checked ? 1 : 0}
          max={max}
          value={count}
          onChange={(event) => onCountChange(Number(event.target.value))}
          className={INPUT_CLASS}
        />
      </label>
    </div>
  );
}

function Metric({
  label,
  value,
}: {
  label: string;
  value?: number | null;
}) {
  return (
    <div className="rounded-xl bg-slate-50 px-2 py-2 dark:bg-slate-800">
      <p className="text-sm font-black">{value?.toFixed(0) ?? "—"}%</p>
      <p className="text-[10px] font-bold uppercase text-slate-400">{label}</p>
    </div>
  );
}
