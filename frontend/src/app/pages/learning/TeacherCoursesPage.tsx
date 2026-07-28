import { useCallback, useEffect, useState, type FormEvent } from "react";
import { useNavigate } from "react-router";
import {
  Archive,
  ArrowRight,
  BookOpen,
  Eye,
  EyeOff,
  FilePenLine,
  KeyRound,
  Plus,
  Search,
  Send,
  RotateCcw,
  Users,
  X,
} from "lucide-react";
import { toast } from "sonner";
import {
  getLearningErrorMessage,
  learningApi,
  type Course,
  type CourseStatus,
} from "../../services/learningApi";

const emptyForm = {
  title: "",
  description: "",
  enrollmentPassword: "",
};

export function TeacherCoursesPage() {
  const navigate = useNavigate();
  const [courses, setCourses] = useState<Course[]>([]);
  const [loading, setLoading] = useState(true);
  const [query, setQuery] = useState("");
  const [showCreate, setShowCreate] = useState(false);
  const [showPassword, setShowPassword] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [workingId, setWorkingId] = useState<number | null>(null);
  const [form, setForm] = useState(emptyForm);

  const loadCourses = useCallback(async () => {
    setLoading(true);
    try {
      const { data } = await learningApi.getTeachingCourses();
      setCourses(data || []);
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to load your courses."));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadCourses();
  }, [loadCourses]);

  const handleCreate = async (event: FormEvent) => {
    event.preventDefault();
    if (form.enrollmentPassword.length < 6) {
      toast.error("Enrollment password must contain at least 6 characters.");
      return;
    }
    setSubmitting(true);
    try {
      const { data } = await learningApi.createCourse({
        title: form.title.trim(),
        description: form.description.trim(),
        enrollmentPassword: form.enrollmentPassword,
      });
      setCourses((current) => [data, ...current]);
      setForm(emptyForm);
      setShowCreate(false);
      toast.success("Course created as a draft.");
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to create course."));
    } finally {
      setSubmitting(false);
    }
  };

  const updateStatus = async (course: Course, nextStatus: CourseStatus) => {
    setWorkingId(course.id);
    try {
      const { data } = await learningApi.updateStatus(course.id, nextStatus);
      setCourses((current) =>
        current.map((item) => (item.id === data.id ? data : item)),
      );
      const messages: Record<CourseStatus, string> = {
        DRAFT: "Course moved to draft.",
        PUBLISHED:
          course.status === "ARCHIVED"
            ? "Course republished."
            : "Course published.",
        ARCHIVED: "Course archived.",
      };
      toast.success(messages[nextStatus]);
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to update course status."));
    } finally {
      setWorkingId(null);
    }
  };

  const normalizedQuery = query.trim().toLowerCase();
  const filtered = courses.filter(
    (course) =>
      !normalizedQuery ||
      course.title.toLowerCase().includes(normalizedQuery) ||
      course.description?.toLowerCase().includes(normalizedQuery),
  );

  return (
    <div className="space-y-7">
      <header className="flex flex-col justify-between gap-4 md:flex-row md:items-end">
        <div>
          <p className="text-sm font-bold text-blue-600">Teacher workspace</p>
          <h1 className="mt-1 text-3xl font-black tracking-tight text-slate-900 dark:text-white">
            My Courses
          </h1>
          <p className="mt-2 text-sm text-slate-500">
            Build focused learning spaces and share the enrollment password with your students.
          </p>
        </div>
        <button
          type="button"
          onClick={() => setShowCreate(true)}
          className="inline-flex items-center justify-center gap-2 rounded-xl bg-blue-600 px-5 py-3 text-sm font-bold text-white shadow-lg shadow-blue-500/20 hover:bg-blue-700"
        >
          <Plus className="h-4 w-4" />
          Create Course
        </button>
      </header>

      <section className="grid gap-4 sm:grid-cols-3">
        {[
          ["Total courses", courses.length, BookOpen, "text-blue-600 bg-blue-50"],
          [
            "Published",
            courses.filter((course) => course.status === "PUBLISHED").length,
            Send,
            "text-emerald-600 bg-emerald-50",
          ],
          [
            "Total learners",
            courses.reduce((sum, course) => sum + Number(course.learnerCount || 0), 0),
            Users,
            "text-violet-600 bg-violet-50",
          ],
        ].map(([label, value, Icon, color]) => {
          const StatIcon = Icon as typeof BookOpen;
          return (
            <div
              key={String(label)}
              className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900"
            >
              <div className={`flex h-10 w-10 items-center justify-center rounded-xl ${color}`}>
                <StatIcon className="h-5 w-5" />
              </div>
              <p className="mt-4 text-sm text-slate-500">{label}</p>
              <p className="text-2xl font-black text-slate-900 dark:text-white">{value}</p>
            </div>
          );
        })}
      </section>

      <section className="rounded-[1.75rem] border border-slate-200 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900">
        <div className="relative max-w-md">
          <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="Search your courses..."
            className="h-11 w-full rounded-xl border border-slate-200 bg-slate-50 pl-10 pr-4 text-sm outline-none focus:border-blue-500 focus:ring-4 focus:ring-blue-500/10 dark:border-slate-700 dark:bg-slate-800"
          />
        </div>

        {loading ? (
          <div className="mt-6 grid gap-5 md:grid-cols-2 xl:grid-cols-3">
            {[0, 1, 2].map((item) => (
              <div key={item} className="h-64 animate-pulse rounded-2xl bg-slate-100 dark:bg-slate-800" />
            ))}
          </div>
        ) : filtered.length === 0 ? (
          <div className="py-16 text-center">
            <BookOpen className="mx-auto h-11 w-11 text-slate-300" />
            <h3 className="mt-4 text-lg font-bold">No courses found</h3>
            <p className="mt-1 text-sm text-slate-500">
              Create a draft course to start building your learning experience.
            </p>
          </div>
        ) : (
          <div className="mt-6 grid gap-5 md:grid-cols-2 xl:grid-cols-3">
            {filtered.map((course) => (
              <article
                key={course.id}
                className="overflow-hidden rounded-2xl border border-slate-200 bg-white transition hover:-translate-y-1 hover:shadow-xl dark:border-slate-800 dark:bg-slate-900"
              >
                <div className="h-2 bg-gradient-to-r from-blue-600 to-indigo-600" />
                <div className="p-5">
                  <div className="flex items-center justify-between">
                    <span
                      className={`rounded-full px-3 py-1 text-xs font-bold ${
                        course.status === "PUBLISHED"
                          ? "bg-emerald-50 text-emerald-700"
                          : course.status === "ARCHIVED"
                            ? "bg-slate-100 text-slate-600"
                            : "bg-amber-50 text-amber-700"
                      }`}
                    >
                      {course.status}
                    </span>
                    <span className="inline-flex items-center gap-1 text-xs font-semibold text-slate-500">
                      <Users className="h-4 w-4" /> {course.learnerCount}
                    </span>
                  </div>
                  <h2 className="mt-4 line-clamp-1 text-xl font-black text-slate-900 dark:text-white">
                    {course.title}
                  </h2>
                  <p className="mt-2 line-clamp-2 min-h-10 text-sm leading-5 text-slate-500">
                    {course.description || "No description provided."}
                  </p>
                  <div className="mt-5 flex items-center gap-2">
                    <KeyRound className="h-4 w-4 text-slate-400" />
                    <span className="text-xs font-semibold text-slate-500">
                      Enrollment password enabled
                    </span>
                  </div>
                  <div className="mt-5 flex gap-2">
                    <button
                      type="button"
                      onClick={() => navigate(`/app/learning/courses/${course.id}`)}
                      className="inline-flex flex-1 items-center justify-center gap-2 rounded-xl bg-blue-600 px-4 py-2.5 text-sm font-bold text-white hover:bg-blue-700"
                    >
                      Manage <ArrowRight className="h-4 w-4" />
                    </button>
                    {course.status === "DRAFT" && (
                      <button
                        type="button"
                        disabled={workingId === course.id}
                        onClick={() => void updateStatus(course, "PUBLISHED")}
                        className="rounded-xl border border-emerald-200 p-2.5 text-emerald-600 hover:bg-emerald-50 disabled:opacity-50"
                        title="Publish course"
                      >
                        <Send className="h-4 w-4" />
                      </button>
                    )}
                    {course.status === "PUBLISHED" && (
                      <button
                        type="button"
                        disabled={workingId === course.id}
                        onClick={() => void updateStatus(course, "ARCHIVED")}
                        className="rounded-xl border border-slate-200 p-2.5 text-slate-500 hover:bg-slate-50 disabled:opacity-50"
                        title="Archive course"
                      >
                        <Archive className="h-4 w-4" />
                      </button>
                    )}
                    {course.status === "ARCHIVED" && (
                      <>
                        <button
                          type="button"
                          disabled={workingId === course.id}
                          onClick={() => void updateStatus(course, "DRAFT")}
                          className="rounded-xl border border-amber-200 p-2.5 text-amber-600 hover:bg-amber-50 disabled:opacity-50"
                          title="Move to draft"
                        >
                          <FilePenLine className="h-4 w-4" />
                        </button>
                        <button
                          type="button"
                          disabled={workingId === course.id}
                          onClick={() => void updateStatus(course, "PUBLISHED")}
                          className="rounded-xl border border-emerald-200 p-2.5 text-emerald-600 hover:bg-emerald-50 disabled:opacity-50"
                          title="Republish course"
                        >
                          <RotateCcw className="h-4 w-4" />
                        </button>
                      </>
                    )}
                  </div>
                </div>
              </article>
            ))}
          </div>
        )}
      </section>

      {showCreate && (
        <div className="fixed inset-0 z-[10000] flex items-center justify-center bg-slate-950/55 p-4 backdrop-blur-sm">
          <div className="w-full max-w-xl rounded-[1.75rem] border border-slate-200 bg-white p-6 shadow-2xl dark:border-slate-700 dark:bg-slate-900">
            <div className="flex items-start justify-between">
              <div>
                <h2 className="text-2xl font-black">Create a new course</h2>
                <p className="mt-1 text-sm text-slate-500">
                  The course starts as a draft. Publish it when it is ready.
                </p>
              </div>
              <button
                type="button"
                onClick={() => setShowCreate(false)}
                className="rounded-lg p-2 text-slate-400 hover:bg-slate-100"
              >
                <X className="h-5 w-5" />
              </button>
            </div>

            <form onSubmit={handleCreate} className="mt-6 space-y-5">
              <label className="block">
                <span className="mb-2 block text-sm font-bold">Course title</span>
                <input
                  required
                  maxLength={255}
                  value={form.title}
                  onChange={(event) => setForm({ ...form, title: event.target.value })}
                  placeholder="e.g. AI Fundamentals"
                  className="h-12 w-full rounded-xl border border-slate-200 px-4 outline-none focus:border-blue-500 focus:ring-4 focus:ring-blue-500/10 dark:border-slate-700 dark:bg-slate-800"
                />
              </label>
              <label className="block">
                <span className="mb-2 block text-sm font-bold">Description</span>
                <textarea
                  rows={4}
                  maxLength={5000}
                  value={form.description}
                  onChange={(event) => setForm({ ...form, description: event.target.value })}
                  placeholder="What will students learn?"
                  className="w-full resize-none rounded-xl border border-slate-200 px-4 py-3 outline-none focus:border-blue-500 focus:ring-4 focus:ring-blue-500/10 dark:border-slate-700 dark:bg-slate-800"
                />
              </label>
              <label className="block">
                <span className="mb-2 block text-sm font-bold">Enrollment password</span>
                <div className="relative">
                  <KeyRound className="absolute left-4 top-1/2 h-5 w-5 -translate-y-1/2 text-slate-400" />
                  <input
                    required
                    minLength={6}
                    maxLength={64}
                    type={showPassword ? "text" : "password"}
                    value={form.enrollmentPassword}
                    onChange={(event) =>
                      setForm({ ...form, enrollmentPassword: event.target.value })
                    }
                    placeholder="6–64 characters"
                    className="h-12 w-full rounded-xl border border-slate-200 pl-12 pr-12 outline-none focus:border-blue-500 focus:ring-4 focus:ring-blue-500/10 dark:border-slate-700 dark:bg-slate-800"
                  />
                  <button
                    type="button"
                    onClick={() => setShowPassword((value) => !value)}
                    className="absolute right-3 top-1/2 -translate-y-1/2 rounded-lg p-2 text-slate-400"
                  >
                    {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                </div>
                <span className="mt-2 block text-xs text-slate-500">
                  Store this password safely. The server only keeps a secure hash.
                </span>
              </label>
              <div className="flex justify-end gap-3 pt-2">
                <button
                  type="button"
                  onClick={() => setShowCreate(false)}
                  className="rounded-xl border border-slate-200 px-5 py-3 text-sm font-bold"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={submitting}
                  className="rounded-xl bg-blue-600 px-5 py-3 text-sm font-bold text-white disabled:opacity-60"
                >
                  {submitting ? "Creating..." : "Create course"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
