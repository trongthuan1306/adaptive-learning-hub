import { useCallback, useEffect, useMemo, useState } from "react";
import { useNavigate } from "react-router";
import {
  ArrowRight,
  BookOpen,
  CheckCircle2,
  Compass,
  KeyRound,
  LockKeyhole,
  Search,
  Users,
  X,
} from "lucide-react";
import { toast } from "sonner";
import {
  getLearningErrorMessage,
  learningApi,
  type Course,
} from "../../services/learningApi";

type StudentCoursesPageProps = {
  mode: "enrolled" | "discover";
};

export function StudentCoursesPage({ mode }: StudentCoursesPageProps) {
  const navigate = useNavigate();
  const [courses, setCourses] = useState<Course[]>([]);
  const [loading, setLoading] = useState(true);
  const [query, setQuery] = useState("");
  const [selected, setSelected] = useState<Course | null>(null);
  const [password, setPassword] = useState("");
  const [joining, setJoining] = useState(false);

  const loadCourses = useCallback(async () => {
    setLoading(true);
    try {
      const { data } =
        mode === "discover"
          ? await learningApi.getAvailableCourses()
          : await learningApi.getEnrolledCourses();
      setCourses(data || []);
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to load courses."));
    } finally {
      setLoading(false);
    }
  }, [mode]);

  useEffect(() => {
    void loadCourses();
  }, [loadCourses]);

  const filtered = useMemo(() => {
    const normalized = query.trim().toLowerCase();
    return courses.filter(
      (course) =>
        !normalized ||
        course.title.toLowerCase().includes(normalized) ||
        course.teacherName.toLowerCase().includes(normalized) ||
        course.description?.toLowerCase().includes(normalized),
    );
  }, [courses, query]);

  const join = async () => {
    if (!selected || !password) return;
    setJoining(true);
    try {
      await learningApi.joinCourse(selected.id, password);
      toast.success(`You joined ${selected.title}.`);
      setSelected(null);
      setPassword("");
      setCourses((current) => current.filter((course) => course.id !== selected.id));
      navigate(`/app/learning/courses/${selected.id}`);
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to join course."));
    } finally {
      setJoining(false);
    }
  };

  return (
    <div className="space-y-7">
      <header className="flex flex-col justify-between gap-4 md:flex-row md:items-end">
        <div>
          <p className="text-sm font-bold text-blue-600">Student workspace</p>
          <h1 className="mt-1 text-3xl font-black tracking-tight text-slate-900 dark:text-white">
            {mode === "discover" ? "Discover Courses" : "My Courses"}
          </h1>
          <p className="mt-2 text-sm text-slate-500">
            {mode === "discover"
              ? "Choose a published course and enter the password from your teacher."
              : "All courses you have successfully joined."}
          </p>
        </div>
        <button
          type="button"
          onClick={() =>
            navigate(
              mode === "discover"
                ? "/app/learning/courses"
                : "/app/learning/courses/discover",
            )
          }
          className="inline-flex items-center justify-center gap-2 rounded-xl border border-blue-200 bg-white px-5 py-3 text-sm font-bold text-blue-600 hover:bg-blue-50 dark:bg-slate-900"
        >
          {mode === "discover" ? <BookOpen className="h-4 w-4" /> : <Compass className="h-4 w-4" />}
          {mode === "discover" ? "My courses" : "Discover courses"}
        </button>
      </header>

      <section className="rounded-[1.75rem] border border-slate-200 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900">
        <div className="relative max-w-md">
          <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="Search course or teacher..."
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
            {mode === "discover" ? (
              <Compass className="mx-auto h-12 w-12 text-slate-300" />
            ) : (
              <BookOpen className="mx-auto h-12 w-12 text-slate-300" />
            )}
            <h2 className="mt-4 text-lg font-black">
              {mode === "discover" ? "No available courses" : "You have not joined a course yet"}
            </h2>
            <p className="mt-1 text-sm text-slate-500">
              {mode === "discover"
                ? "Published courses will appear here."
                : "Open Discover Courses and use the password shared by your teacher."}
            </p>
          </div>
        ) : (
          <div className="mt-6 grid gap-5 md:grid-cols-2 xl:grid-cols-3">
            {filtered.map((course, index) => (
              <article
                key={course.id}
                className="overflow-hidden rounded-2xl border border-slate-200 transition hover:-translate-y-1 hover:shadow-xl dark:border-slate-800"
              >
                <div
                  className={`flex h-28 items-end bg-gradient-to-br p-5 text-white ${
                    index % 3 === 0
                      ? "from-blue-500 to-indigo-700"
                      : index % 3 === 1
                        ? "from-violet-500 to-fuchsia-700"
                        : "from-cyan-500 to-blue-700"
                  }`}
                >
                  <BookOpen className="h-9 w-9 opacity-80" />
                </div>
                <div className="p-5">
                  <h2 className="line-clamp-1 text-xl font-black">{course.title}</h2>
                  <p className="mt-1 text-sm font-semibold text-blue-600">
                    {course.teacherName}
                  </p>
                  <p className="mt-3 line-clamp-2 min-h-10 text-sm text-slate-500">
                    {course.description || "No description provided."}
                  </p>
                  <div className="mt-4 flex items-center justify-between text-xs font-semibold text-slate-500">
                    <span className="inline-flex items-center gap-1">
                      <Users className="h-4 w-4" /> {course.learnerCount} learners
                    </span>
                    <span className="inline-flex items-center gap-1">
                      {mode === "discover" ? (
                        <><LockKeyhole className="h-4 w-4" /> Password required</>
                      ) : (
                        <><CheckCircle2 className="h-4 w-4 text-emerald-500" /> Enrolled</>
                      )}
                    </span>
                  </div>
                  <button
                    type="button"
                    onClick={() =>
                      mode === "discover"
                        ? setSelected(course)
                        : navigate(`/app/learning/courses/${course.id}`)
                    }
                    className="mt-5 inline-flex w-full items-center justify-center gap-2 rounded-xl bg-blue-600 px-4 py-3 text-sm font-bold text-white hover:bg-blue-700"
                  >
                    {mode === "discover" ? "Join course" : "Open course"}
                    <ArrowRight className="h-4 w-4" />
                  </button>
                </div>
              </article>
            ))}
          </div>
        )}
      </section>

      {selected && (
        <div className="fixed inset-0 z-[10000] flex items-center justify-center bg-slate-950/55 p-4 backdrop-blur-sm">
          <div className="w-full max-w-md rounded-[1.75rem] bg-white p-6 shadow-2xl dark:bg-slate-900">
            <div className="flex items-start justify-between">
              <div>
                <p className="text-sm font-bold text-blue-600">Join course</p>
                <h2 className="mt-1 text-2xl font-black">{selected.title}</h2>
                <p className="mt-1 text-sm text-slate-500">Teacher: {selected.teacherName}</p>
              </div>
              <button
                type="button"
                onClick={() => {
                  setSelected(null);
                  setPassword("");
                }}
                className="rounded-lg p-2 text-slate-400 hover:bg-slate-100"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            <label className="mt-6 block">
              <span className="mb-2 block text-sm font-bold">Course password</span>
              <div className="relative">
                <KeyRound className="absolute left-4 top-1/2 h-5 w-5 -translate-y-1/2 text-slate-400" />
                <input
                  autoFocus
                  type="password"
                  value={password}
                  onChange={(event) => setPassword(event.target.value)}
                  onKeyDown={(event) => {
                    if (event.key === "Enter") void join();
                  }}
                  placeholder="Enter the password from your teacher"
                  className="h-12 w-full rounded-xl border border-slate-200 pl-12 pr-4 outline-none focus:border-blue-500 focus:ring-4 focus:ring-blue-500/10 dark:border-slate-700 dark:bg-slate-800"
                />
              </div>
            </label>
            <button
              type="button"
              onClick={() => void join()}
              disabled={!password || joining}
              className="mt-5 w-full rounded-xl bg-blue-600 px-5 py-3 text-sm font-bold text-white disabled:opacity-50"
            >
              {joining ? "Joining..." : "Join course"}
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
