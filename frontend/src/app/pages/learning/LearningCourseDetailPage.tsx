import { useCallback, useEffect, useState, type FormEvent } from "react";
import { useNavigate, useParams } from "react-router";
import {
  ArrowLeft,
  Archive,
  BarChart3,
  BookOpen,
  Calendar,
  CheckCircle2,
  BrainCircuit,
  FileQuestion,
  LayoutDashboard,
  KeyRound,
  FilePenLine,
  LockKeyhole,
  Map,
  Mail,
  Send,
  Sparkles,
  Target,
  RotateCcw,
  UserRound,
  Users,
  X,
} from "lucide-react";
import { toast } from "sonner";
import {
  getLearningErrorMessage,
  getLearningRole,
  learningApi,
  type Course,
  type CourseEnrollment,
  type CourseStatus,
  type StudentCourseProgress,
} from "../../services/learningApi";
import { CourseContentPanel } from "./CourseContentPanel";
import { CourseSkillsPanel } from "./CourseSkillsPanel";
import { CourseQuizPanel } from "./CourseQuizPanel";
import { CourseLearningStrategiesPanel } from "./CourseLearningStrategiesPanel";
import { CourseEssayPanel } from "./CourseEssayPanel";
import { CourseLearningPathsPanel } from "./CourseLearningPathsPanel";
import { ClassProgressPanel } from "./ClassProgressPanel";

type CourseTab =
  | "overview"
  | "content"
  | "skills"
  | "strategies"
  | "paths"
  | "quizzes"
  | "class-progress"
  | "members";

export function LearningCourseDetailPage() {
  const { courseId } = useParams();
  const navigate = useNavigate();
  const numericCourseId = Number(courseId);
  const isTeacher = getLearningRole() === "TEACHER";
  const [course, setCourse] = useState<Course | null>(null);
  const [learners, setLearners] = useState<CourseEnrollment[]>([]);
  const [loading, setLoading] = useState(true);
  const [working, setWorking] = useState(false);
  const [showPasswordDialog, setShowPasswordDialog] = useState(false);
  const [newPassword, setNewPassword] = useState("");
  const [activeTab, setActiveTab] = useState<CourseTab>("overview");
  const [quizStudentId, setQuizStudentId] = useState<number | undefined>();
  const [studentProgress, setStudentProgress] = useState<StudentCourseProgress | null>(null);
  const [progressLoading, setProgressLoading] = useState(false);

  const load = useCallback(async () => {
    if (!Number.isInteger(numericCourseId) || numericCourseId <= 0) return;
    setLoading(true);
    try {
      const [{ data: courseData }, learnerResult] = await Promise.all([
        learningApi.getCourse(numericCourseId),
        isTeacher
          ? learningApi.getLearners(numericCourseId)
          : Promise.resolve({ data: [] as CourseEnrollment[] }),
      ]);
      setCourse(courseData);
      setLearners(learnerResult.data || []);
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to open this course."));
    } finally {
      setLoading(false);
    }
  }, [isTeacher, numericCourseId]);

  useEffect(() => {
    void load();
  }, [load]);

  const changeStatus = async (nextStatus: CourseStatus) => {
    if (!course) return;
    setWorking(true);
    try {
      const previousStatus = course.status;
      const { data } = await learningApi.updateStatus(course.id, nextStatus);
      setCourse(data);
      const messages: Record<CourseStatus, string> = {
        DRAFT: "Course moved to draft and hidden from discovery.",
        PUBLISHED:
          previousStatus === "ARCHIVED"
            ? "Course republished. Students can discover it again."
            : "Course published. Students can now discover it.",
        ARCHIVED: "Course archived. New students can no longer join.",
      };
      toast.success(messages[nextStatus]);
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to update course status."));
    } finally {
      setWorking(false);
    }
  };

  const updatePassword = async (event: FormEvent) => {
    event.preventDefault();
    if (!course || newPassword.length < 6) return;
    setWorking(true);
    try {
      const { data } = await learningApi.updateEnrollmentPassword(
        course.id,
        newPassword,
      );
      setCourse(data);
      setShowPasswordDialog(false);
      setNewPassword("");
      toast.success("Enrollment password updated.");
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to update password."));
    } finally {
      setWorking(false);
    }
  };

  const openStudentProgress = async (studentId: number) => {
    setProgressLoading(true);
    try {
      const { data } = await learningApi.getLearnerProgress(course.id, studentId);
      setStudentProgress(data);
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Không thể tải tiến độ học sinh."));
    } finally {
      setProgressLoading(false);
    }
  };

  if (loading) {
    return (
      <div className="space-y-5">
        <div className="h-64 animate-pulse rounded-[2rem] bg-slate-200 dark:bg-slate-800" />
        <div className="h-72 animate-pulse rounded-[2rem] bg-slate-200 dark:bg-slate-800" />
      </div>
    );
  }

  if (!course) {
    return (
      <div className="rounded-[2rem] border border-slate-200 bg-white py-20 text-center dark:border-slate-800 dark:bg-slate-900">
        <BookOpen className="mx-auto h-12 w-12 text-slate-300" />
        <h1 className="mt-4 text-xl font-black">Course unavailable</h1>
        <button
          type="button"
          onClick={() => navigate("/app/learning")}
          className="mt-5 rounded-xl bg-blue-600 px-5 py-3 text-sm font-bold text-white"
        >
          Back to learning
        </button>
      </div>
    );
  }

  return (
    <div className="space-y-7">
      <button
        type="button"
        onClick={() => navigate(-1)}
        className="inline-flex items-center gap-2 text-sm font-bold text-slate-500 hover:text-blue-600"
      >
        <ArrowLeft className="h-4 w-4" /> Back
      </button>

      <section className="relative overflow-hidden rounded-[2rem] bg-gradient-to-br from-blue-600 to-indigo-800 p-7 text-white shadow-xl shadow-blue-500/20 md:p-10">
        <div className="relative z-10 max-w-3xl">
          <div className="flex flex-wrap items-center gap-2">
            <span className="rounded-full bg-white/15 px-3 py-1 text-xs font-extrabold tracking-wide">
              {course.status}
            </span>
            <span className="inline-flex items-center gap-1 rounded-full bg-white/15 px-3 py-1 text-xs font-bold">
              <LockKeyhole className="h-3.5 w-3.5" /> Password protected
            </span>
          </div>
          <h1 className="mt-5 text-3xl font-black tracking-tight md:text-4xl">{course.title}</h1>
          <p className="mt-3 max-w-2xl text-sm leading-6 text-blue-100 md:text-base">
            {course.description || "No course description has been added yet."}
          </p>
          <div className="mt-6 flex flex-wrap gap-5 text-sm font-semibold text-blue-100">
            <span className="inline-flex items-center gap-2">
              <UserRound className="h-4 w-4" /> {course.teacherName}
            </span>
            <span className="inline-flex items-center gap-2">
              <Users className="h-4 w-4" /> {course.learnerCount} learners
            </span>
            <span className="inline-flex items-center gap-2">
              <Calendar className="h-4 w-4" /> Created{" "}
              {new Date(course.createdAt).toLocaleDateString()}
            </span>
          </div>
          {isTeacher && (
            <div className="mt-7 flex flex-wrap gap-3">
              {course.status === "DRAFT" && (
                <button
                  type="button"
                  disabled={working}
                  onClick={() => void changeStatus("PUBLISHED")}
                  className="inline-flex items-center gap-2 rounded-xl bg-white px-5 py-3 text-sm font-bold text-blue-700 disabled:opacity-50"
                >
                  <Send className="h-4 w-4" /> Publish course
                </button>
              )}
              {course.status === "PUBLISHED" && (
                <button
                  type="button"
                  disabled={working}
                  onClick={() => void changeStatus("ARCHIVED")}
                  className="inline-flex items-center gap-2 rounded-xl bg-white px-5 py-3 text-sm font-bold text-blue-700 disabled:opacity-50"
                >
                  <Archive className="h-4 w-4" /> Archive course
                </button>
              )}
              {course.status === "ARCHIVED" && (
                <>
                  <button
                    type="button"
                    disabled={working}
                    onClick={() => void changeStatus("DRAFT")}
                    className="inline-flex items-center gap-2 rounded-xl bg-white px-5 py-3 text-sm font-bold text-amber-700 disabled:opacity-50"
                  >
                    <FilePenLine className="h-4 w-4" /> Move to draft
                  </button>
                  <button
                    type="button"
                    disabled={working}
                    onClick={() => void changeStatus("PUBLISHED")}
                    className="inline-flex items-center gap-2 rounded-xl bg-emerald-400 px-5 py-3 text-sm font-bold text-emerald-950 disabled:opacity-50"
                  >
                    <RotateCcw className="h-4 w-4" /> Republish
                  </button>
                </>
              )}
              <button
                type="button"
                onClick={() => setShowPasswordDialog(true)}
                className="inline-flex items-center gap-2 rounded-xl border border-white/40 px-5 py-3 text-sm font-bold hover:bg-white/10"
              >
                <KeyRound className="h-4 w-4" /> Change password
              </button>
            </div>
          )}
        </div>
        <Sparkles className="absolute -right-10 -top-10 h-72 w-72 text-white/10" />
      </section>

      <nav className="sticky top-0 z-30 -mx-2 overflow-x-auto rounded-2xl border border-slate-200 bg-white/95 p-2 shadow-sm backdrop-blur dark:border-slate-800 dark:bg-slate-900/95">
        <div className="flex min-w-max gap-1">
          {[
            { id: "overview" as const, label: "Tổng quan", icon: LayoutDashboard },
            { id: "content" as const, label: "Nội dung", icon: BookOpen },
            ...(isTeacher
              ? [
                  { id: "skills" as const, label: "Skills", icon: BrainCircuit },
                  { id: "strategies" as const, label: "Chiến lược", icon: Target },
                ]
              : []),
            { id: "paths" as const, label: "Lộ trình", icon: Map },
            { id: "quizzes" as const, label: "Test", icon: FileQuestion },
            ...(isTeacher
              ? [
                  {
                    id: "class-progress" as const,
                    label: "Tiến độ lớp",
                    icon: BarChart3,
                  },
                ]
              : []),
            ...(isTeacher
              ? [{ id: "members" as const, label: "Thành viên", icon: Users }]
              : []),
          ].map((tab) => {
            const Icon = tab.icon;
            const selected = activeTab === tab.id;
            return (
              <button
                key={tab.id}
                type="button"
                onClick={() => setActiveTab(tab.id)}
                className={`inline-flex items-center gap-2 rounded-xl px-4 py-2.5 text-sm font-bold transition ${
                  selected
                    ? "bg-blue-600 text-white shadow-md shadow-blue-500/20"
                    : "text-slate-500 hover:bg-slate-100 hover:text-slate-900 dark:hover:bg-slate-800 dark:hover:text-white"
                }`}
              >
                <Icon className="h-4 w-4" />
                {tab.label}
                {tab.id === "members" && (
                  <span className={`rounded-full px-2 py-0.5 text-[10px] ${
                    selected ? "bg-white/20 text-white" : "bg-slate-100 text-slate-500"
                  }`}>
                    {learners.length}
                  </span>
                )}
              </button>
            );
          })}
        </div>
      </nav>

      {activeTab === "overview" && (
        <section className="grid gap-5 lg:grid-cols-[1.4fr_0.8fr]">
          <div className="rounded-[1.75rem] border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
            <p className="text-sm font-bold text-blue-600">Thông tin khóa học</p>
            <h2 className="mt-1 text-xl font-black">{course.title}</h2>
            <p className="mt-3 text-sm leading-6 text-slate-600 dark:text-slate-300">
              {course.description || "Khóa học chưa có mô tả."}
            </p>
            <div className="mt-6 grid gap-3 sm:grid-cols-3">
              <div className="rounded-2xl bg-blue-50 p-4 dark:bg-blue-500/10">
                <Users className="h-5 w-5 text-blue-600" />
                <p className="mt-3 text-2xl font-black">{course.learnerCount}</p>
                <p className="text-xs font-semibold text-slate-500">Học sinh</p>
              </div>
              <div className="rounded-2xl bg-violet-50 p-4 dark:bg-violet-500/10">
                <UserRound className="h-5 w-5 text-violet-600" />
                <p className="mt-3 truncate font-black">{course.teacherName}</p>
                <p className="text-xs font-semibold text-slate-500">Giáo viên</p>
              </div>
              <div className="rounded-2xl bg-emerald-50 p-4 dark:bg-emerald-500/10">
                <CheckCircle2 className="h-5 w-5 text-emerald-600" />
                <p className="mt-3 font-black">{course.status}</p>
                <p className="text-xs font-semibold text-slate-500">Trạng thái</p>
              </div>
            </div>
          </div>

          <aside className="space-y-5">
            <div className="rounded-[1.75rem] border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
              <h2 className="text-lg font-black">
                {isTeacher ? "Mức độ sẵn sàng" : "Trạng thái học tập"}
              </h2>
              <div className="mt-5 space-y-4">
                {[
                  ["Truy cập khóa học", true],
                  ["Nội dung bài học", true],
                  ["Bài kiểm tra", true],
                  ["Phân tích kỹ năng", isTeacher],
                ].map(([label, complete]) => (
                  <div key={String(label)} className="flex items-center justify-between">
                    <span className="text-sm font-semibold text-slate-600 dark:text-slate-300">
                      {label}
                    </span>
                    {complete ? (
                      <CheckCircle2 className="h-5 w-5 text-emerald-500" />
                    ) : (
                      <span className="rounded-full bg-slate-100 px-2 py-1 text-[10px] font-bold uppercase text-slate-500">
                        Chưa có
                      </span>
                    )}
                  </div>
                ))}
              </div>
            </div>
          </aside>
        </section>
      )}

      {activeTab === "content" && (
        <CourseContentPanel courseId={course.id} isTeacher={isTeacher} />
      )}

      {activeTab === "skills" && isTeacher && (
        <CourseSkillsPanel courseId={course.id} />
      )}

      {activeTab === "strategies" && isTeacher && (
        <CourseLearningStrategiesPanel
          courseId={course.id}
          onViewStudent={(studentId) => void openStudentProgress(studentId)}
        />
      )}

      {activeTab === "paths" && (
        <CourseLearningPathsPanel
          courseId={course.id}
          isTeacher={isTeacher}
          onOpenAssessments={(studentId) => {
            setQuizStudentId(studentId);
            setActiveTab("quizzes");
            window.scrollTo({ top: 0, behavior: "smooth" });
          }}
        />
      )}

      {activeTab === "quizzes" && (
        <div className="grid items-start gap-6 xl:grid-cols-2">
          <div className="min-w-0">
            <CourseQuizPanel
              courseId={course.id}
              isTeacher={isTeacher}
              initialAssignedStudentId={quizStudentId}
              splitView
            />
          </div>
          <div className="min-w-0">
            <CourseEssayPanel
              courseId={course.id}
              isTeacher={isTeacher}
              splitView
            />
          </div>
        </div>
      )}

      {activeTab === "class-progress" && isTeacher && (
        <ClassProgressPanel
          courseId={course.id}
          onViewStudent={(studentId) => void openStudentProgress(studentId)}
          onOpenTests={() => setActiveTab("quizzes")}
          onOpenPaths={() => setActiveTab("paths")}
        />
      )}

      {activeTab === "members" && isTeacher && (
        <section className="rounded-[1.75rem] border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
              <div className="flex items-center justify-between">
                <div>
                  <p className="text-sm font-bold text-blue-600">Class roster</p>
                  <h2 className="mt-1 text-xl font-black">Enrolled students</h2>
                </div>
                <span className="rounded-full bg-blue-50 px-3 py-1 text-sm font-bold text-blue-700">
                  {learners.length}
                </span>
              </div>
              {learners.length === 0 ? (
                <div className="mt-5 rounded-2xl bg-slate-50 py-10 text-center dark:bg-slate-800/50">
                  <Users className="mx-auto h-9 w-9 text-slate-300" />
                  <p className="mt-3 font-bold">No students have joined yet</p>
                  <p className="mt-1 text-sm text-slate-500">
                    Publish the course and share its enrollment password.
                  </p>
                </div>
              ) : (
                <div className="mt-5 overflow-hidden rounded-2xl border border-slate-200 dark:border-slate-800">
                  {learners.map((enrollment) => (
                    <div
                      key={enrollment.id}
                      className="flex items-center gap-4 border-b border-slate-100 p-4 last:border-0 dark:border-slate-800"
                    >
                      <div className="flex h-10 w-10 items-center justify-center rounded-full bg-blue-100 font-black text-blue-700">
                        {enrollment.learnerName.slice(0, 1).toUpperCase()}
                      </div>
                      <div className="min-w-0 flex-1">
                        <p className="truncate font-bold">{enrollment.learnerName}</p>
                        <p className="flex items-center gap-1 truncate text-xs text-slate-500">
                          <Mail className="h-3 w-3" /> {enrollment.learnerEmail}
                        </p>
                      </div>
                      <span className="rounded-full bg-emerald-50 px-3 py-1 text-xs font-bold text-emerald-700">
                        {enrollment.status}
                      </span>
                      <button
                        type="button"
                        disabled={progressLoading}
                        onClick={() => void openStudentProgress(enrollment.learnerId)}
                        className="rounded-xl bg-blue-600 px-3 py-2 text-xs font-bold text-white disabled:opacity-50"
                      >
                        Xem tiến độ
                      </button>
                    </div>
                  ))}
                </div>
              )}
        </section>
      )}

      {studentProgress && (
        <div
          className="fixed inset-0 z-[10000] overflow-y-auto bg-slate-950/60 p-4 backdrop-blur-sm"
          onClick={() => setStudentProgress(null)}
        >
          <div
            className="mx-auto my-8 max-w-5xl rounded-[2rem] bg-slate-50 p-6 shadow-2xl dark:bg-slate-950 md:p-8"
            onClick={(event) => event.stopPropagation()}
          >
            <div className="flex items-start justify-between gap-4">
              <div>
                <p className="text-sm font-bold text-blue-600">Tiến độ học sinh</p>
                <h2 className="mt-1 text-2xl font-black">{studentProgress.studentName}</h2>
                <p className="mt-1 text-sm text-slate-500">{studentProgress.studentEmail}</p>
              </div>
              <button onClick={() => setStudentProgress(null)} className="rounded-xl bg-white p-2 shadow-sm dark:bg-slate-900"><X /></button>
            </div>

            <div className="mt-6 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
              <div className="rounded-2xl bg-white p-4 shadow-sm dark:bg-slate-900">
                <p className="text-xs font-bold text-slate-500">Hoàn thành bài học</p>
                <p className="mt-2 text-2xl font-black text-blue-600">{studentProgress.lessonCompletionPercentage}%</p>
                <p className="text-xs text-slate-500">{studentProgress.completedLessons}/{studentProgress.totalLessons} Lesson</p>
              </div>
              <div className="rounded-2xl bg-white p-4 shadow-sm dark:bg-slate-900">
                <p className="text-xs font-bold text-slate-500">Quiz đã làm</p>
                <p className="mt-2 text-2xl font-black">{studentProgress.completedQuizCount}</p>
              </div>
              <div className="rounded-2xl bg-white p-4 shadow-sm dark:bg-slate-900">
                <p className="text-xs font-bold text-slate-500">Điểm Quiz trung bình</p>
                <p className="mt-2 text-2xl font-black text-violet-600">
                  {studentProgress.averageQuizScore == null ? "—" : `${studentProgress.averageQuizScore.toFixed(1)}%`}
                </p>
              </div>
              <div className="rounded-2xl bg-white p-4 shadow-sm dark:bg-slate-900">
                <p className="text-xs font-bold text-slate-500">Nhóm hiện tại</p>
                <p className="mt-2 text-lg font-black text-amber-600">
                  {studentProgress.currentClassification}
                </p>
                <p className="mt-1 text-xs text-slate-500">
                  {studentProgress.classificationScore == null
                    ? "Chưa đủ dữ liệu"
                    : `${studentProgress.classificationScore.toFixed(1)} điểm`}
                </p>
              </div>
            </div>

            <section className="mt-5 rounded-2xl border border-blue-100 bg-blue-50/70 p-5 dark:border-blue-900/50 dark:bg-blue-950/20">
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <h3 className="font-black text-slate-900 dark:text-white">Căn cứ phân loại</h3>
                  <p className="mt-1 text-sm text-slate-600 dark:text-slate-300">
                    {studentProgress.classificationReason}
                  </p>
                </div>
                {studentProgress.classificationUpdatedAt && (
                  <span className="rounded-full bg-white px-3 py-1 text-xs font-bold text-slate-500 shadow-sm dark:bg-slate-900">
                    Cập nhật {new Date(studentProgress.classificationUpdatedAt).toLocaleString()}
                  </span>
                )}
              </div>
              <div className="mt-4 grid gap-3 sm:grid-cols-3">
                <div className="rounded-xl bg-white p-3 dark:bg-slate-900">
                  <p className="text-xs font-bold text-slate-500">Mastery · 70%</p>
                  <p className="mt-1 text-lg font-black">
                    {studentProgress.classificationMasteryAverage?.toFixed(1) ?? "—"}%
                  </p>
                </div>
                <div className="rounded-xl bg-white p-3 dark:bg-slate-900">
                  <p className="text-xs font-bold text-slate-500">5 quiz gần nhất · 20%</p>
                  <p className="mt-1 text-lg font-black">
                    {studentProgress.classificationRecentQuizAverage?.toFixed(1) ?? "—"}%
                  </p>
                </div>
                <div className="rounded-xl bg-white p-3 dark:bg-slate-900">
                  <p className="text-xs font-bold text-slate-500">Tiến độ lesson · 10%</p>
                  <p className="mt-1 text-lg font-black">
                    {studentProgress.classificationLessonCompletion?.toFixed(1) ?? "—"}%
                  </p>
                </div>
              </div>
              <p className="mt-3 text-xs font-semibold text-slate-500">
                Bằng chứng: {studentProgress.completedQuizCount} quiz ·{" "}
                {studentProgress.assessedSkillCount} skill ·{" "}
                {studentProgress.answeredQuestionCount} câu trả lời
              </p>
            </section>

            <div className="mt-6 grid gap-5 lg:grid-cols-2">
              <section className="rounded-2xl bg-white p-5 shadow-sm dark:bg-slate-900">
                <h3 className="font-black">Tiến độ Lesson</h3>
                <div className="mt-4 max-h-80 space-y-2 overflow-y-auto">
                  {!studentProgress.lessons.length && <p className="text-sm text-slate-500">Course chưa có Lesson được phát hành.</p>}
                  {studentProgress.lessons.map((lesson) => (
                    <div key={lesson.lessonId} className="flex items-center gap-3 rounded-xl border border-slate-100 p-3 dark:border-slate-800">
                      <CheckCircle2 className={`h-5 w-5 ${lesson.completed ? "text-emerald-500" : "text-slate-300"}`} />
                      <div className="min-w-0 flex-1">
                        <p className="truncate text-sm font-bold">{lesson.lessonTitle}</p>
                        <p className="truncate text-xs text-slate-500">{lesson.moduleTitle}</p>
                      </div>
                      <span className="text-xs font-bold text-slate-500">{lesson.completed ? "Đã học" : "Chưa học"}</span>
                    </div>
                  ))}
                </div>
              </section>

              <section className="rounded-2xl bg-white p-5 shadow-sm dark:bg-slate-900">
                <h3 className="font-black">Năng lực theo Skill</h3>
                <div className="mt-4 max-h-80 space-y-3 overflow-y-auto">
                  {!studentProgress.skills.length && <p className="text-sm text-slate-500">Chưa có dữ liệu đánh giá Skill.</p>}
                  {studentProgress.skills.map((skill) => (
                    <div key={skill.skillId}>
                      <div className="flex justify-between text-sm"><b>{skill.skillName}</b><b>{skill.masteryScore.toFixed(0)}% · {skill.level}</b></div>
                      <div className="mt-2 h-2 overflow-hidden rounded-full bg-slate-100">
                        <div className={`h-full rounded-full ${skill.masteryScore < 50 ? "bg-rose-500" : skill.masteryScore < 80 ? "bg-amber-500" : "bg-emerald-500"}`} style={{ width: `${skill.masteryScore}%` }} />
                      </div>
                      <p className="mt-1 text-xs text-slate-500">{skill.correctCount} đúng · {skill.incorrectCount} sai · {skill.assessmentCount} lần đánh giá</p>
                    </div>
                  ))}
                </div>
              </section>
            </div>

            <section className="mt-5 rounded-2xl bg-white p-5 shadow-sm dark:bg-slate-900">
              <h3 className="font-black">Lịch sử Quiz</h3>
              <div className="mt-4 overflow-x-auto">
                {!studentProgress.quizAttempts.length ? <p className="text-sm text-slate-500">Học sinh chưa hoàn thành Quiz nào.</p> : (
                  <table className="w-full min-w-[600px] text-left text-sm">
                    <thead className="text-xs uppercase text-slate-500"><tr><th className="pb-3">Quiz</th><th className="pb-3">Điểm</th><th className="pb-3">Kết quả</th><th className="pb-3">Thời gian</th><th className="pb-3">Ngày nộp</th></tr></thead>
                    <tbody>{studentProgress.quizAttempts.map((attempt) => (
                      <tr key={attempt.attemptId} className="border-t border-slate-100 dark:border-slate-800">
                        <td className="py-3 font-bold">{attempt.quizTitle}</td>
                        <td>{attempt.percentage.toFixed(1)}%</td>
                        <td className={attempt.passed ? "font-bold text-emerald-600" : "font-bold text-rose-600"}>{attempt.passed ? "Đạt" : "Chưa đạt"}</td>
                        <td>{Math.ceil(attempt.durationSeconds / 60)} phút</td>
                        <td>{new Date(attempt.submittedAt).toLocaleString()}</td>
                      </tr>
                    ))}</tbody>
                  </table>
                )}
              </div>
            </section>

            <section className="mt-5 rounded-2xl bg-white p-5 shadow-sm dark:bg-slate-900">
              <h3 className="font-black">Lịch sử chuyển nhóm</h3>
              {!studentProgress.classificationHistory.length ? (
                <p className="mt-3 text-sm text-slate-500">
                  Chưa có lần chuyển nhóm nào được ghi nhận.
                </p>
              ) : (
                <div className="mt-4 space-y-3">
                  {studentProgress.classificationHistory.map((item) => (
                    <div
                      key={item.id}
                      className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-100 p-3 dark:border-slate-800"
                    >
                      <div>
                        <p className="text-sm font-black">
                          {item.previousClassification} → {item.currentClassification}
                        </p>
                        <p className="mt-1 text-xs text-slate-500">
                          {new Date(item.changedAt).toLocaleString()}
                        </p>
                      </div>
                      <span className="rounded-full bg-amber-50 px-3 py-1 text-xs font-black text-amber-700">
                        {item.overallScore.toFixed(1)} điểm
                      </span>
                    </div>
                  ))}
                </div>
              )}
            </section>
          </div>
        </div>
      )}

      {showPasswordDialog && (
        <div className="fixed inset-0 z-[10000] flex items-center justify-center bg-slate-950/55 p-4 backdrop-blur-sm">
          <form
            onSubmit={updatePassword}
            className="w-full max-w-md rounded-[1.75rem] bg-white p-6 shadow-2xl dark:bg-slate-900"
          >
            <div className="flex items-start justify-between">
              <div>
                <p className="text-sm font-bold text-blue-600">Course security</p>
                <h2 className="mt-1 text-2xl font-black">Change password</h2>
              </div>
              <button
                type="button"
                onClick={() => setShowPasswordDialog(false)}
                className="rounded-lg p-2 text-slate-400 hover:bg-slate-100"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            <label className="mt-6 block">
              <span className="mb-2 block text-sm font-bold">New enrollment password</span>
              <input
                required
                minLength={6}
                maxLength={64}
                type="password"
                value={newPassword}
                onChange={(event) => setNewPassword(event.target.value)}
                placeholder="6–64 characters"
                className="h-12 w-full rounded-xl border border-slate-200 px-4 outline-none focus:border-blue-500 focus:ring-4 focus:ring-blue-500/10 dark:border-slate-700 dark:bg-slate-800"
              />
            </label>
            <button
              type="submit"
              disabled={working || newPassword.length < 6}
              className="mt-5 w-full rounded-xl bg-blue-600 px-5 py-3 text-sm font-bold text-white disabled:opacity-50"
            >
              {working ? "Updating..." : "Update password"}
            </button>
          </form>
        </div>
      )}
    </div>
  );
}
