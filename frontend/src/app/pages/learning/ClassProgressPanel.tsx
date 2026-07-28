import {
  useCallback,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from "react";
import {
  AlertTriangle,
  ArrowRight,
  BookOpenCheck,
  BrainCircuit,
  CheckCircle2,
  Clock3,
  FilePenLine,
  RefreshCw,
  Search,
  ShieldAlert,
  TrendingDown,
  Trophy,
  UserRoundX,
  Users,
} from "lucide-react";
import { toast } from "sonner";
import {
  getLearningErrorMessage,
  learningApi,
  type ClassDashboardSummary,
  type StudentClassification,
  type StudentCourseProgress,
} from "../../services/learningApi";

type Period = "WEEK" | "MONTH" | "ALL";

const EMPTY_SUMMARY: ClassDashboardSummary = {
  essaysProcessing: 0,
  essaysWaitingForReview: 0,
  essaysReadyToRelease: 0,
  promptInjectionSubmissions: 0,
  completedPathsWithoutNext: 0,
};

export function ClassProgressPanel({
  courseId,
  onViewStudent,
  onOpenTests,
  onOpenPaths,
}: {
  courseId: number;
  onViewStudent: (studentId: number) => void;
  onOpenTests: () => void;
  onOpenPaths: () => void;
}) {
  const [rows, setRows] = useState<StudentCourseProgress[]>([]);
  const [summary, setSummary] =
    useState<ClassDashboardSummary>(EMPTY_SUMMARY);
  const [loading, setLoading] = useState(true);
  const [search, setSearch] = useState("");
  const [classification, setClassification] =
    useState<StudentClassification | "ALL">("ALL");
  const [progress, setProgress] = useState<"ALL" | "LOW" | "MID" | "HIGH">(
    "ALL",
  );
  const [period, setPeriod] = useState<Period>("MONTH");

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const [progressResponse, summaryResponse] = await Promise.all([
        learningApi.getClassProgress(courseId),
        learningApi.getClassDashboardSummary(courseId),
      ]);
      setRows(progressResponse.data || []);
      setSummary(summaryResponse.data || EMPTY_SUMMARY);
    } catch (error) {
      toast.error(
        getLearningErrorMessage(error, "Không thể tải dashboard tiến độ lớp."),
      );
    } finally {
      setLoading(false);
    }
  }, [courseId]);

  useEffect(() => {
    void load();
  }, [load]);

  const cutoff = useMemo(() => {
    if (period === "ALL") return null;
    const value = new Date();
    value.setDate(value.getDate() - (period === "WEEK" ? 7 : 30));
    return value;
  }, [period]);

  const filtered = useMemo(() => {
    const keyword = search.trim().toLocaleLowerCase("vi");
    return rows.filter((row) => {
      const matchesSearch =
        !keyword ||
        `${row.studentName} ${row.studentEmail}`
          .toLocaleLowerCase("vi")
          .includes(keyword);
      const matchesClassification =
        classification === "ALL" ||
        row.currentClassification === classification;
      const value = row.lessonCompletionPercentage;
      const matchesProgress =
        progress === "ALL" ||
        (progress === "LOW" && value < 40) ||
        (progress === "MID" && value >= 40 && value < 80) ||
        (progress === "HIGH" && value >= 80);
      return matchesSearch && matchesClassification && matchesProgress;
    });
  }, [classification, progress, rows, search]);

  const metrics = useMemo(() => buildMetrics(rows, cutoff), [cutoff, rows]);
  const averageCompletion = average(
    rows.map((row) => row.lessonCompletionPercentage),
  );
  const quizValues = rows
    .map((row) => row.averageQuizScore)
    .filter((value): value is number => value != null);

  if (loading) {
    return (
      <div className="h-[680px] animate-pulse rounded-[1.75rem] bg-slate-200 dark:bg-slate-800" />
    );
  }

  return (
    <div className="space-y-5">
      <section className="flex flex-wrap items-center justify-between gap-4 rounded-[1.75rem] border border-slate-200 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900">
        <div>
          <p className="text-sm font-bold text-blue-600">Trung tâm điều hành</p>
          <h2 className="mt-1 text-2xl font-black">Tiến độ và can thiệp lớp học</h2>
          <p className="mt-1 text-sm text-slate-500">
            Ưu tiên những việc giáo viên cần xử lý trước.
          </p>
        </div>
        <div className="flex gap-2">
          <select
            value={period}
            onChange={(event) => setPeriod(event.target.value as Period)}
            className="rounded-xl border border-slate-200 px-3 py-2 text-sm font-bold dark:border-slate-700 dark:bg-slate-800"
          >
            <option value="WEEK">7 ngày gần đây</option>
            <option value="MONTH">30 ngày gần đây</option>
            <option value="ALL">Toàn bộ thời gian</option>
          </select>
          <button
            type="button"
            onClick={() => void load()}
            className="inline-flex items-center gap-2 rounded-xl border px-3 py-2 text-sm font-bold"
          >
            <RefreshCw className="h-4 w-4" /> Làm mới
          </button>
        </div>
      </section>

      <section className="grid gap-4 sm:grid-cols-2 xl:grid-cols-5">
        <Kpi icon={<Users />} label="Học sinh" value={String(rows.length)} />
        <Kpi
          icon={<BookOpenCheck />}
          label="Hoàn thành trung bình"
          value={`${averageCompletion.toFixed(1)}%`}
        />
        <Kpi
          icon={<Trophy />}
          label="Điểm kiểm tra trung bình"
          value={quizValues.length ? `${average(quizValues).toFixed(1)}%` : "—"}
        />
        <Kpi
          icon={<AlertTriangle />}
          label="Cần hỗ trợ"
          value={String(metrics.classification.NEEDS_SUPPORT)}
          tone="rose"
        />
        <Kpi
          icon={<BrainCircuit />}
          label="Có từ 2 skill rất yếu"
          value={String(metrics.multipleVeryWeak.length)}
          tone="amber"
        />
      </section>

      <section className="grid items-start gap-5 xl:grid-cols-[1.15fr_.85fr]">
        <div className="rounded-[1.75rem] border border-slate-200 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900">
          <div className="flex items-center justify-between">
            <div>
              <p className="text-sm font-bold text-rose-600">Cần xử lý</p>
              <h3 className="mt-1 text-xl font-black">Hàng đợi ưu tiên</h3>
            </div>
            <span className="rounded-full bg-rose-50 px-3 py-1 text-xs font-black text-rose-700">
              {metrics.actionTotal +
                summary.essaysWaitingForReview +
                summary.promptInjectionSubmissions +
                summary.completedPathsWithoutNext}{" "}
              tín hiệu
            </span>
          </div>
          <div className="mt-4 grid gap-3 sm:grid-cols-2">
            <ActionCard
              icon={<FilePenLine />}
              title="Tự luận chờ giáo viên"
              detail={`${summary.essaysWaitingForReview} chờ duyệt · ${summary.essaysReadyToRelease} chờ phát hành`}
              count={summary.essaysWaitingForReview + summary.essaysReadyToRelease}
              tone="blue"
              onClick={onOpenTests}
            />
            <ActionCard
              icon={<ShieldAlert />}
              title="Cảnh báo prompt injection"
              detail="Bài cần được kiểm tra thủ công trước khi phát hành"
              count={summary.promptInjectionSubmissions}
              tone="rose"
              onClick={onOpenTests}
            />
            <ActionCard
              icon={<UserRoundX />}
              title="Không hoạt động 7 ngày"
              detail={names(metrics.inactive)}
              count={metrics.inactive.length}
              tone="amber"
              onClick={() => openFirst(metrics.inactive, onViewStudent)}
            />
            <ActionCard
              icon={<TrendingDown />}
              title="Vừa chuyển sang cần hỗ trợ"
              detail={names(metrics.droppedToSupport)}
              count={metrics.droppedToSupport.length}
              tone="rose"
              onClick={() => openFirst(metrics.droppedToSupport, onViewStudent)}
            />
            <ActionCard
              icon={<AlertTriangle />}
              title="Không đạt 3 bài liên tiếp"
              detail={names(metrics.repeatedFailures)}
              count={metrics.repeatedFailures.length}
              tone="amber"
              onClick={() => openFirst(metrics.repeatedFailures, onViewStudent)}
            />
            <ActionCard
              icon={<CheckCircle2 />}
              title="Lộ trình xong, chưa có bước tiếp"
              detail="Mở lộ trình để tạo hoặc duyệt lộ trình kế tiếp"
              count={summary.completedPathsWithoutNext}
              tone="emerald"
              onClick={onOpenPaths}
            />
          </div>
          {summary.essaysProcessing > 0 && (
            <p className="mt-4 rounded-xl bg-violet-50 px-4 py-3 text-sm font-semibold text-violet-700">
              <Clock3 className="mr-2 inline h-4 w-4" />
              {summary.essaysProcessing} bài tự luận đang chờ hoặc đang được AI
              xử lý.
            </p>
          )}
        </div>

        <div className="space-y-5">
          <Distribution values={metrics.classification} total={rows.length} />
          <ActivityTrend weeks={metrics.weeks} />
        </div>
      </section>

      <section className="grid gap-5 lg:grid-cols-2">
        <div className="rounded-[1.75rem] border border-slate-200 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900">
          <p className="text-sm font-bold text-violet-600">Năng lực toàn lớp</p>
          <h3 className="mt-1 text-xl font-black">Skill yếu phổ biến</h3>
          <div className="mt-4 space-y-4">
            {metrics.weakSkills.slice(0, 6).map((skill) => (
              <div key={skill.skillId}>
                <div className="flex justify-between gap-3 text-sm">
                  <span className="font-bold">{skill.skillName}</span>
                  <span className="text-slate-500">
                    {skill.weakCount} học sinh yếu · TB {skill.average.toFixed(0)}%
                  </span>
                </div>
                <div className="mt-2 h-2 overflow-hidden rounded-full bg-slate-100 dark:bg-slate-800">
                  <div
                    className="h-full rounded-full bg-gradient-to-r from-rose-500 to-amber-400"
                    style={{
                      width: `${rows.length ? (skill.weakCount / rows.length) * 100 : 0}%`,
                    }}
                  />
                </div>
              </div>
            ))}
            {!metrics.weakSkills.length && (
              <p className="py-8 text-center text-sm text-slate-500">
                Chưa có dữ liệu skill để tổng hợp.
              </p>
            )}
          </div>
        </div>
        <div className="rounded-[1.75rem] border border-slate-200 bg-gradient-to-br from-blue-600 to-violet-700 p-6 text-white shadow-sm">
          <p className="text-sm font-bold text-blue-100">Gợi ý can thiệp</p>
          <h3 className="mt-1 text-xl font-black">Ưu tiên theo dữ liệu hiện tại</h3>
          <div className="mt-5 space-y-3 text-sm">
            <Suggestion
              text={`${metrics.multipleVeryWeak.length} học sinh có ít nhất 2 skill dưới 40%: xem chi tiết và giao lộ trình Review.`}
            />
            <Suggestion
              text={`${metrics.weakSkills[0]?.weakCount || 0} học sinh đang yếu ở skill phổ biến nhất: cân nhắc bổ sung bài giảng chung.`}
            />
            <Suggestion
              text={`${metrics.droppedToSupport.length} học sinh vừa tụt nhóm trong khoảng thời gian đã chọn.`}
            />
          </div>
        </div>
      </section>

      <StudentTable
        rows={filtered}
        search={search}
        setSearch={setSearch}
        classification={classification}
        setClassification={setClassification}
        progress={progress}
        setProgress={setProgress}
        onViewStudent={onViewStudent}
      />
    </div>
  );
}

function buildMetrics(rows: StudentCourseProgress[], cutoff: Date | null) {
  const classification: Record<StudentClassification, number> = {
    UNASSESSED: 0,
    NEEDS_SUPPORT: 0,
    AVERAGE: 0,
    ADVANCED: 0,
  };
  const skills = new Map<
    number,
    { skillId: number; skillName: string; sum: number; count: number; weakCount: number }
  >();
  const now = Date.now();
  const inactive: StudentCourseProgress[] = [];
  const droppedToSupport: StudentCourseProgress[] = [];
  const repeatedFailures: StudentCourseProgress[] = [];
  const multipleVeryWeak: StudentCourseProgress[] = [];
  const weeks = [0, 0, 0, 0];

  rows.forEach((row) => {
    classification[row.currentClassification]++;
    row.skills.forEach((skill) => {
      const aggregate = skills.get(skill.skillId) || {
        skillId: skill.skillId,
        skillName: skill.skillName,
        sum: 0,
        count: 0,
        weakCount: 0,
      };
      aggregate.sum += skill.masteryScore;
      aggregate.count++;
      if (skill.masteryScore < 60) aggregate.weakCount++;
      skills.set(skill.skillId, aggregate);
    });
    if (row.skills.filter((skill) => skill.masteryScore < 40).length >= 2) {
      multipleVeryWeak.push(row);
    }
    const activityDates = [
      row.enrolledAt,
      ...row.lessons.map((lesson) => lesson.completedAt).filter(Boolean),
      ...row.quizAttempts.map((attempt) => attempt.submittedAt).filter(Boolean),
      ...row.skills.map((skill) => skill.lastAssessedAt).filter(Boolean),
    ] as string[];
    const lastActivity = Math.max(
      ...activityDates.map((value) => new Date(value).getTime()).filter(Number.isFinite),
    );
    if (Number.isFinite(lastActivity) && now - lastActivity >= 7 * 86400000) {
      inactive.push(row);
    }
    const dropped = row.classificationHistory.find(
      (item) =>
        item.currentClassification === "NEEDS_SUPPORT" &&
        item.previousClassification !== "NEEDS_SUPPORT" &&
        (!cutoff || new Date(item.changedAt) >= cutoff),
    );
    if (dropped) droppedToSupport.push(row);
    if (
      row.quizAttempts.length >= 3 &&
      row.quizAttempts.slice(0, 3).every((attempt) => !attempt.passed)
    ) {
      repeatedFailures.push(row);
    }
    activityDates.forEach((value) => {
      const age = Math.floor((now - new Date(value).getTime()) / (7 * 86400000));
      if (age >= 0 && age < 4) weeks[3 - age]++;
    });
  });

  return {
    classification,
    inactive,
    droppedToSupport,
    repeatedFailures,
    multipleVeryWeak,
    weakSkills: [...skills.values()]
      .map((skill) => ({ ...skill, average: skill.sum / skill.count }))
      .filter((skill) => skill.weakCount > 0)
      .sort((a, b) => b.weakCount - a.weakCount || a.average - b.average),
    weeks,
    actionTotal:
      inactive.length + droppedToSupport.length + repeatedFailures.length,
  };
}

function StudentTable({
  rows,
  search,
  setSearch,
  classification,
  setClassification,
  progress,
  setProgress,
  onViewStudent,
}: {
  rows: StudentCourseProgress[];
  search: string;
  setSearch: (value: string) => void;
  classification: StudentClassification | "ALL";
  setClassification: (value: StudentClassification | "ALL") => void;
  progress: "ALL" | "LOW" | "MID" | "HIGH";
  setProgress: (value: "ALL" | "LOW" | "MID" | "HIGH") => void;
  onViewStudent: (studentId: number) => void;
}) {
  return (
    <section className="rounded-[1.75rem] border border-slate-200 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900">
      <p className="text-sm font-bold text-blue-600">Toàn lớp</p>
      <h3 className="mt-1 text-xl font-black">Danh sách tiến độ học sinh</h3>
      <div className="mt-5 grid gap-3 lg:grid-cols-[1fr_210px_210px]">
        <label className="relative">
          <Search className="absolute left-3 top-3 h-4 w-4 text-slate-400" />
          <input
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            placeholder="Tìm tên hoặc email học sinh"
            className="w-full rounded-xl border border-slate-200 py-2.5 pl-9 pr-3 text-sm dark:border-slate-700 dark:bg-slate-800"
          />
        </label>
        <select
          value={classification}
          onChange={(event) =>
            setClassification(event.target.value as StudentClassification | "ALL")
          }
          className="rounded-xl border border-slate-200 px-3 py-2.5 text-sm dark:border-slate-700 dark:bg-slate-800"
        >
          <option value="ALL">Mọi nhóm năng lực</option>
          <option value="UNASSESSED">Chưa đánh giá</option>
          <option value="NEEDS_SUPPORT">Cần hỗ trợ</option>
          <option value="AVERAGE">Trung bình</option>
          <option value="ADVANCED">Nâng cao</option>
        </select>
        <select
          value={progress}
          onChange={(event) =>
            setProgress(event.target.value as "ALL" | "LOW" | "MID" | "HIGH")
          }
          className="rounded-xl border border-slate-200 px-3 py-2.5 text-sm dark:border-slate-700 dark:bg-slate-800"
        >
          <option value="ALL">Mọi mức tiến độ</option>
          <option value="LOW">Dưới 40%</option>
          <option value="MID">Từ 40% đến dưới 80%</option>
          <option value="HIGH">Từ 80% trở lên</option>
        </select>
      </div>
      <div className="mt-5 overflow-x-auto rounded-2xl border border-slate-200 dark:border-slate-800">
        <table className="w-full min-w-[1000px] text-left text-sm">
          <thead className="bg-slate-50 text-xs uppercase text-slate-500 dark:bg-slate-800/70">
            <tr>
              <th className="px-4 py-3">Học sinh</th>
              <th className="px-4 py-3">Bài học</th>
              <th className="px-4 py-3">Kiểm tra</th>
              <th className="px-4 py-3">Skill yếu</th>
              <th className="px-4 py-3">Phân loại</th>
              <th className="px-4 py-3">Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => {
              const weak = row.skills.filter((skill) => skill.masteryScore < 60);
              return (
                <tr
                  key={row.studentId}
                  className="border-t border-slate-100 hover:bg-blue-50/40 dark:border-slate-800"
                >
                  <td className="px-4 py-4">
                    <p className="font-black">{row.studentName}</p>
                    <p className="text-xs text-slate-500">{row.studentEmail}</p>
                  </td>
                  <td className="px-4 py-4 font-bold">
                    {row.lessonCompletionPercentage}%
                    <p className="text-xs font-normal text-slate-500">
                      {row.completedLessons}/{row.totalLessons} bài
                    </p>
                  </td>
                  <td className="px-4 py-4 font-bold">
                    {row.averageQuizScore == null
                      ? "—"
                      : `${row.averageQuizScore.toFixed(1)}%`}
                    <p className="text-xs font-normal text-slate-500">
                      {row.completedQuizCount} lượt
                    </p>
                  </td>
                  <td className="max-w-72 px-4 py-4">
                    <div className="flex flex-wrap gap-1">
                      {weak.slice(0, 3).map((skill) => (
                        <span
                          key={skill.skillId}
                          className="rounded-full bg-rose-50 px-2 py-1 text-xs font-bold text-rose-700"
                        >
                          {skill.skillName} {skill.masteryScore.toFixed(0)}%
                        </span>
                      ))}
                      {!weak.length && <span className="text-slate-400">Không có</span>}
                    </div>
                  </td>
                  <td className="px-4 py-4">
                    <Classification value={row.currentClassification} />
                  </td>
                  <td className="px-4 py-4">
                    <button
                      type="button"
                      onClick={() => onViewStudent(row.studentId)}
                      className="rounded-xl bg-blue-600 px-3 py-2 text-xs font-black text-white"
                    >
                      Xem chi tiết
                    </button>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
        {!rows.length && (
          <div className="py-12 text-center text-sm font-semibold text-slate-500">
            Không có học sinh phù hợp bộ lọc.
          </div>
        )}
      </div>
    </section>
  );
}

function Distribution({
  values,
  total,
}: {
  values: Record<StudentClassification, number>;
  total: number;
}) {
  const items: Array<[StudentClassification, string, string]> = [
    ["ADVANCED", "Nâng cao", "bg-emerald-500"],
    ["AVERAGE", "Trung bình", "bg-amber-400"],
    ["NEEDS_SUPPORT", "Cần hỗ trợ", "bg-rose-500"],
    ["UNASSESSED", "Chưa đánh giá", "bg-slate-400"],
  ];
  return (
    <div className="rounded-[1.75rem] border border-slate-200 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900">
      <p className="text-sm font-bold text-emerald-600">Phân bố năng lực</p>
      <div className="mt-4 space-y-3">
        {items.map(([key, label, color]) => (
          <div key={key}>
            <div className="flex justify-between text-sm">
              <span className="font-bold">{label}</span>
              <span>{values[key]} học sinh</span>
            </div>
            <div className="mt-1.5 h-2 rounded-full bg-slate-100 dark:bg-slate-800">
              <div
                className={`h-full rounded-full ${color}`}
                style={{ width: `${total ? (values[key] / total) * 100 : 0}%` }}
              />
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}

function ActivityTrend({ weeks }: { weeks: number[] }) {
  const max = Math.max(...weeks, 1);
  return (
    <div className="rounded-[1.75rem] border border-slate-200 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900">
      <p className="text-sm font-bold text-blue-600">Hoạt động 4 tuần</p>
      <div className="mt-4 flex h-24 items-end gap-3">
        {weeks.map((value, index) => (
          <div key={index} className="flex flex-1 flex-col items-center gap-1">
            <span className="text-xs font-black">{value}</span>
            <div
              className="w-full rounded-t-lg bg-gradient-to-t from-blue-600 to-cyan-400"
              style={{ height: `${Math.max(8, (value / max) * 68)}px` }}
            />
            <span className="text-[10px] text-slate-500">T-{3 - index}</span>
          </div>
        ))}
      </div>
    </div>
  );
}

function ActionCard({
  icon,
  title,
  detail,
  count,
  tone,
  onClick,
}: {
  icon: ReactNode;
  title: string;
  detail: string;
  count: number;
  tone: "blue" | "rose" | "amber" | "emerald";
  onClick: () => void;
}) {
  const tones = {
    blue: "bg-blue-50 text-blue-700 dark:bg-blue-950/30",
    rose: "bg-rose-50 text-rose-700 dark:bg-rose-950/30",
    amber: "bg-amber-50 text-amber-700 dark:bg-amber-950/30",
    emerald: "bg-emerald-50 text-emerald-700 dark:bg-emerald-950/30",
  };
  return (
    <button
      type="button"
      onClick={onClick}
      disabled={count === 0}
      className="group flex items-start gap-3 rounded-2xl border border-slate-200 p-4 text-left transition hover:-translate-y-0.5 hover:shadow-md disabled:cursor-default disabled:opacity-55 dark:border-slate-800"
    >
      <span className={`rounded-xl p-2 [&>svg]:h-5 [&>svg]:w-5 ${tones[tone]}`}>
        {icon}
      </span>
      <span className="min-w-0 flex-1">
        <span className="flex items-center justify-between gap-2 font-black">
          {title}
          <span className="text-lg">{count}</span>
        </span>
        <span className="mt-1 line-clamp-2 block text-xs text-slate-500">
          {detail}
        </span>
      </span>
      <ArrowRight className="mt-1 h-4 w-4 text-slate-300 group-hover:text-blue-600" />
    </button>
  );
}

function Kpi({
  icon,
  label,
  value,
  tone = "blue",
}: {
  icon: ReactNode;
  label: string;
  value: string;
  tone?: "blue" | "rose" | "amber";
}) {
  const color = {
    blue: "text-blue-600",
    rose: "text-rose-600",
    amber: "text-amber-600",
  }[tone];
  return (
    <div className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm dark:border-slate-800 dark:bg-slate-900">
      <div className={`${color} [&>svg]:h-5 [&>svg]:w-5`}>{icon}</div>
      <p className="mt-3 text-2xl font-black">{value}</p>
      <p className="mt-1 text-xs font-bold text-slate-500">{label}</p>
    </div>
  );
}

function Classification({ value }: { value: StudentClassification }) {
  const values = {
    UNASSESSED: ["Chưa đánh giá", "bg-slate-100 text-slate-600"],
    NEEDS_SUPPORT: ["Cần hỗ trợ", "bg-rose-50 text-rose-700"],
    AVERAGE: ["Trung bình", "bg-amber-50 text-amber-700"],
    ADVANCED: ["Nâng cao", "bg-emerald-50 text-emerald-700"],
  } satisfies Record<StudentClassification, [string, string]>;
  return (
    <span className={`rounded-full px-3 py-1 text-xs font-black ${values[value][1]}`}>
      {values[value][0]}
    </span>
  );
}

function Suggestion({ text }: { text: string }) {
  return (
    <div className="flex gap-3 rounded-2xl bg-white/10 p-3">
      <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-cyan-300" />
      <p>{text}</p>
    </div>
  );
}

function openFirst(
  values: StudentCourseProgress[],
  open: (studentId: number) => void,
) {
  if (values[0]) open(values[0].studentId);
}

function names(values: StudentCourseProgress[]) {
  if (!values.length) return "Không có trường hợp cần xử lý";
  return values
    .slice(0, 3)
    .map((value) => value.studentName)
    .join(", ");
}

function average(values: number[]) {
  return values.length
    ? values.reduce((sum, value) => sum + value, 0) / values.length
    : 0;
}
