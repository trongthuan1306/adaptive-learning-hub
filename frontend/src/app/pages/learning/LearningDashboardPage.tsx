import { useEffect, useState } from "react";
import { useNavigate } from "react-router";
import {
  ArrowRight,
  BookOpen,
  CircleAlert,
  Compass,
  GraduationCap,
  Plus,
  Sparkles,
  Users,
} from "lucide-react";
import {
  getLearningErrorMessage,
  getLearningRole,
  learningApi,
  type Course,
} from "../../services/learningApi";

const firstName = (): string => {
  let storedName = "";
  try {
    storedName = JSON.parse(localStorage.getItem("user") || "{}")?.fullName || "";
  } catch {
    // Ignore stale or malformed browser data.
  }
  const name =
    localStorage.getItem("fullName") ||
    storedName ||
    "Learner";
  return String(name).trim().split(/\s+/)[0] || "Learner";
};

export function LearningDashboardPage() {
  const navigate = useNavigate();
  const role = getLearningRole();
  const isTeacher = role === "TEACHER";
  const [courses, setCourses] = useState<Course[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    setLoading(true);
    const request = isTeacher
      ? learningApi.getTeachingCourses()
      : learningApi.getEnrolledCourses();
    request
      .then(({ data }) => active && setCourses(data || []))
      .catch((reason) => {
        if (active) {
          setError(getLearningErrorMessage(reason, "Unable to load courses."));
        }
      })
      .finally(() => active && setLoading(false));
    return () => {
      active = false;
    };
  }, [isTeacher]);

  const published = courses.filter((course) => course.status === "PUBLISHED");
  const learnerTotal = courses.reduce(
    (total, course) => total + Number(course.learnerCount || 0),
    0,
  );

  return (
    <div className="space-y-7">
      <section className="relative overflow-hidden rounded-[2rem] bg-gradient-to-br from-blue-600 via-blue-600 to-indigo-700 px-7 py-9 text-white shadow-lg shadow-blue-500/20 md:px-10">
        <div className="relative z-10 max-w-2xl">
          <p className="mb-3 text-xs font-extrabold uppercase tracking-[0.22em] text-blue-100">
            {isTeacher ? "Teacher workspace" : "Personal learning space"}
          </p>
          <h1 className="text-3xl font-black tracking-tight md:text-4xl">
            Welcome back, {firstName()}! 👋
          </h1>
          <p className="mt-3 max-w-xl text-sm leading-6 text-blue-100 md:text-base">
            {isTeacher
              ? "Create focused courses, invite learners, and prepare adaptive learning experiences."
              : "Continue your courses or discover a new class with the password shared by your teacher."}
          </p>
          <div className="mt-7 flex flex-wrap gap-3">
            <button
              type="button"
              onClick={() =>
                navigate(
                  isTeacher
                    ? "/app/learning/teacher/courses"
                    : "/app/learning/courses",
                )
              }
              className="inline-flex items-center gap-2 rounded-xl bg-white px-5 py-3 text-sm font-bold text-blue-700 shadow-sm transition hover:-translate-y-0.5"
            >
              {isTeacher ? <Plus className="h-4 w-4" /> : <BookOpen className="h-4 w-4" />}
              {isTeacher ? "Manage courses" : "Continue learning"}
            </button>
            {!isTeacher && (
              <button
                type="button"
                onClick={() => navigate("/app/learning/courses/discover")}
                className="inline-flex items-center gap-2 rounded-xl border border-white/40 px-5 py-3 text-sm font-bold text-white transition hover:bg-white/10"
              >
                <Compass className="h-4 w-4" />
                Discover courses
              </button>
            )}
          </div>
        </div>
        <Sparkles className="absolute -right-7 -top-8 h-64 w-64 text-white/10" />
      </section>

      <section className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {[
          {
            label: isTeacher ? "My courses" : "Enrolled courses",
            value: courses.length,
            icon: GraduationCap,
            color: "bg-blue-50 text-blue-600 dark:bg-blue-500/10",
          },
          {
            label: isTeacher ? "Published" : "Active courses",
            value: published.length,
            icon: BookOpen,
            color: "bg-violet-50 text-violet-600 dark:bg-violet-500/10",
          },
          {
            label: isTeacher ? "Total learners" : "Pending assignments",
            value: isTeacher ? learnerTotal : "—",
            icon: Users,
            color: "bg-emerald-50 text-emerald-600 dark:bg-emerald-500/10",
          },
          {
            label: isTeacher ? "Need review" : "Learning profile",
            value: "Coming soon",
            icon: CircleAlert,
            color: "bg-amber-50 text-amber-600 dark:bg-amber-500/10",
          },
        ].map((stat) => (
          <div
            key={stat.label}
            className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900"
          >
            <div className={`mb-5 flex h-11 w-11 items-center justify-center rounded-xl ${stat.color}`}>
              <stat.icon className="h-5 w-5" />
            </div>
            <p className="text-sm font-medium text-slate-500">{stat.label}</p>
            <p className="mt-1 text-2xl font-black text-slate-900 dark:text-white">
              {stat.value}
            </p>
          </div>
        ))}
      </section>

      <section className="rounded-[1.75rem] border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
        <div className="flex items-center justify-between gap-4">
          <div>
            <h2 className="text-xl font-black text-slate-900 dark:text-white">
              {isTeacher ? "Recent courses" : "Continue learning"}
            </h2>
            <p className="mt-1 text-sm text-slate-500">
              {isTeacher
                ? "Your newest teaching spaces."
                : "Pick up where you left off."}
            </p>
          </div>
          <button
            type="button"
            onClick={() =>
              navigate(
                isTeacher
                  ? "/app/learning/teacher/courses"
                  : "/app/learning/courses",
              )
            }
            className="inline-flex items-center gap-1 text-sm font-bold text-blue-600"
          >
            View all <ArrowRight className="h-4 w-4" />
          </button>
        </div>

        {loading ? (
          <div className="mt-6 grid gap-4 md:grid-cols-3">
            {[0, 1, 2].map((item) => (
              <div key={item} className="h-40 animate-pulse rounded-2xl bg-slate-100 dark:bg-slate-800" />
            ))}
          </div>
        ) : error ? (
          <p className="mt-6 rounded-xl bg-red-50 p-4 text-sm text-red-600">{error}</p>
        ) : courses.length === 0 ? (
          <div className="mt-6 rounded-2xl border border-dashed border-slate-300 px-6 py-12 text-center dark:border-slate-700">
            <GraduationCap className="mx-auto h-10 w-10 text-slate-300" />
            <h3 className="mt-3 font-bold text-slate-800 dark:text-white">
              {isTeacher ? "Create your first course" : "No enrolled courses yet"}
            </h3>
            <p className="mt-1 text-sm text-slate-500">
              {isTeacher
                ? "Start with a title, description, and enrollment password."
                : "Discover a published course and enter its password to join."}
            </p>
          </div>
        ) : (
          <div className="mt-6 grid gap-4 md:grid-cols-2 lg:grid-cols-3">
            {courses.slice(0, 3).map((course) => (
              <button
                type="button"
                key={course.id}
                onClick={() => navigate(`/app/learning/courses/${course.id}`)}
                className="group rounded-2xl border border-slate-200 p-5 text-left transition hover:-translate-y-1 hover:border-blue-300 hover:shadow-lg dark:border-slate-800"
              >
                <span className="rounded-full bg-blue-50 px-3 py-1 text-xs font-bold text-blue-700 dark:bg-blue-500/10 dark:text-blue-300">
                  {course.status}
                </span>
                <h3 className="mt-4 line-clamp-1 text-lg font-black text-slate-900 dark:text-white">
                  {course.title}
                </h3>
                <p className="mt-2 line-clamp-2 min-h-10 text-sm text-slate-500">
                  {course.description || "No description provided."}
                </p>
                <div className="mt-5 flex items-center justify-between text-xs font-semibold text-slate-500">
                  <span>{course.learnerCount} learners</span>
                  <ArrowRight className="h-4 w-4 text-blue-600 transition group-hover:translate-x-1" />
                </div>
              </button>
            ))}
          </div>
        )}
      </section>
    </div>
  );
}
