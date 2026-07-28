import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import {
  Archive,
  Bot,
  Check,
  LoaderCircle,
  Pencil,
  Plus,
  Sparkles,
  X,
} from "lucide-react";
import { toast } from "sonner";
import {
  getLearningErrorMessage,
  learningApi,
  type CourseModule,
  type CourseSkill,
  type SkillSuggestion,
} from "../../services/learningApi";

export function CourseSkillsPanel({ courseId }: { courseId: number }) {
  const [skills, setSkills] = useState<CourseSkill[]>([]);
  const [suggestions, setSuggestions] = useState<SkillSuggestion[]>([]);
  const [modules, setModules] = useState<CourseModule[]>([]);
  const [loading, setLoading] = useState(true);
  const [workingId, setWorkingId] = useState<number | null>(null);
  const [editor, setEditor] = useState<{
    id?: number;
    name: string;
    description: string;
    lessonIds: number[];
  } | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const [skillResult, suggestionResult, contentResult] = await Promise.all([
        learningApi.getCourseSkills(courseId),
        learningApi.getSkillSuggestions(courseId),
        learningApi.getCourseContent(courseId),
      ]);
      setSkills(skillResult.data || []);
      setSuggestions(suggestionResult.data || []);
      setModules(contentResult.data || []);
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to load course skills."));
    } finally {
      setLoading(false);
    }
  }, [courseId]);

  useEffect(() => {
    void load();
  }, [load]);

  const activeSkills = useMemo(
    () => skills.filter((skill) => skill.status === "ACTIVE"),
    [skills],
  );
  const pending = useMemo(
    () => suggestions.filter((suggestion) => suggestion.status === "PENDING"),
    [suggestions],
  );

  const save = async (event: FormEvent) => {
    event.preventDefault();
    if (!editor) return;
    setWorkingId(editor.id || -1);
    try {
      if (editor.id) {
        await learningApi.updateCourseSkill(courseId, editor.id, {
          name: editor.name.trim(),
          description: editor.description.trim(),
          lessonIds: editor.lessonIds,
        });
      } else {
        await learningApi.createCourseSkill(courseId, {
          name: editor.name.trim(),
          description: editor.description.trim(),
          lessonIds: editor.lessonIds,
        });
      }
      toast.success(editor.id ? "Skill updated." : "Skill added.");
      setEditor(null);
      await load();
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to save skill."));
    } finally {
      setWorkingId(null);
    }
  };

  const archive = async (skill: CourseSkill) => {
    if (!window.confirm(`Archive skill "${skill.name}"?`)) return;
    setWorkingId(skill.id);
    try {
      await learningApi.archiveCourseSkill(courseId, skill.id);
      setSkills((current) =>
        current.map((item) =>
          item.id === skill.id ? { ...item, status: "ARCHIVED" } : item,
        ),
      );
      toast.success("Skill archived.");
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to archive skill."));
    } finally {
      setWorkingId(null);
    }
  };

  const accept = async (suggestion: SkillSuggestion) => {
    const scrollPosition = window.scrollY;
    setWorkingId(suggestion.id);
    try {
      const response = await learningApi.acceptSkillSuggestion(
        courseId,
        suggestion.id,
      );
      setSkills((current) => [
        ...current.filter((skill) => skill.id !== response.data.id),
        response.data,
      ]);
      setSuggestions((current) =>
        current.map((item) =>
          item.id === suggestion.id ? { ...item, status: "APPROVED" } : item,
        ),
      );
      window.requestAnimationFrame(() => {
        window.scrollTo({ top: scrollPosition, behavior: "auto" });
      });
      toast.success(`Accepted "${suggestion.suggestedName}".`);
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to accept suggestion."));
    } finally {
      setWorkingId(null);
    }
  };

  const reject = async (suggestion: SkillSuggestion) => {
    setWorkingId(suggestion.id);
    try {
      await learningApi.rejectSkillSuggestion(
        courseId,
        suggestion.id,
        "Not selected by teacher",
      );
      setSuggestions((current) =>
        current.map((item) =>
          item.id === suggestion.id ? { ...item, status: "REJECTED" } : item,
        ),
      );
      toast.success("Suggestion rejected.");
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to reject suggestion."));
    } finally {
      setWorkingId(null);
    }
  };

  if (loading) {
    return (
      <div className="flex min-h-48 items-center justify-center rounded-[1.75rem] border border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900">
        <LoaderCircle className="h-7 w-7 animate-spin text-blue-600" />
      </div>
    );
  }

  return (
    <>
      <section className="rounded-[1.75rem] border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <p className="text-sm font-bold text-blue-600">Course taxonomy</p>
            <h2 className="mt-1 text-xl font-black">Skills</h2>
            <p className="mt-1 text-sm text-slate-500">
              Only accepted skills will be used for quizzes and learner mastery.
            </p>
          </div>
          <button
            type="button"
            onClick={() =>
              setEditor({ name: "", description: "", lessonIds: [] })
            }
            className="inline-flex items-center gap-2 rounded-xl bg-blue-600 px-4 py-2.5 text-sm font-bold text-white"
          >
            <Plus className="h-4 w-4" /> Add skill
          </button>
        </div>

        <div className="mt-6">
          <div className="mb-3 flex items-center justify-between">
            <h3 className="font-black">Official skills</h3>
            <span className="rounded-full bg-blue-50 px-3 py-1 text-xs font-bold text-blue-700">
              {activeSkills.length} active
            </span>
          </div>
          {activeSkills.length === 0 ? (
            <div className="rounded-2xl border border-dashed border-slate-300 py-9 text-center dark:border-slate-700">
              <Sparkles className="mx-auto h-8 w-8 text-slate-300" />
              <p className="mt-3 font-bold">No official skills yet</p>
              <p className="mt-1 text-xs text-slate-500">
                Add one manually or accept an AI suggestion.
              </p>
            </div>
          ) : (
            <div className="grid gap-3 md:grid-cols-2">
              {activeSkills.map((skill) => (
                <article
                  key={skill.id}
                  className="rounded-2xl border border-slate-200 p-4 dark:border-slate-700"
                >
                  <div className="flex items-start gap-3">
                    <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-blue-50 text-blue-600 dark:bg-blue-500/10">
                      {skill.source === "AI_APPROVED" ? (
                        <Bot className="h-4 w-4" />
                      ) : (
                        <Check className="h-4 w-4" />
                      )}
                    </div>
                    <div className="min-w-0 flex-1">
                      <h4 className="font-black">{skill.name}</h4>
                      <p className="mt-1 line-clamp-2 text-xs leading-5 text-slate-500">
                        {skill.description || "No description"}
                      </p>
                      <span className="mt-2 inline-block text-[10px] font-black uppercase tracking-wide text-blue-600">
                        {skill.source === "AI_APPROVED" ? "AI approved" : "Teacher"}
                      </span>
                      {skill.coverages?.length > 0 && (
                        <div className="mt-2 flex flex-wrap gap-1">
                          {skill.coverages.map((coverage) => (
                            <span
                              key={coverage.lessonId}
                              title={`${coverage.moduleTitle} · ${coverage.lessonTitle}`}
                              className="rounded-full bg-slate-100 px-2 py-1 text-[10px] font-bold text-slate-600 dark:bg-slate-800 dark:text-slate-300"
                            >
                              {coverage.lessonTitle}
                            </span>
                          ))}
                        </div>
                      )}
                    </div>
                    <div className="flex gap-1">
                      <button
                        type="button"
                        title="Edit skill"
                        onClick={() =>
                          setEditor({
                            id: skill.id,
                            name: skill.name,
                            description: skill.description || "",
                            lessonIds:
                              skill.coverages?.map(
                                (coverage) => coverage.lessonId,
                              ) || [],
                          })
                        }
                        className="rounded-lg p-2 text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
                      >
                        <Pencil className="h-4 w-4" />
                      </button>
                      <button
                        type="button"
                        title="Archive skill"
                        disabled={workingId === skill.id}
                        onClick={() => void archive(skill)}
                        className="rounded-lg p-2 text-rose-500 hover:bg-rose-50 disabled:opacity-50"
                      >
                        <Archive className="h-4 w-4" />
                      </button>
                    </div>
                  </div>
                </article>
              ))}
            </div>
          )}
        </div>

        <div className="mt-7 border-t border-slate-100 pt-6 dark:border-slate-800">
          <div className="mb-3 flex items-center justify-between">
            <div>
              <h3 className="font-black">AI suggestions</h3>
              <p className="text-xs text-slate-500">
                Extracted from processed lesson documents.
              </p>
            </div>
            <span className="rounded-full bg-violet-50 px-3 py-1 text-xs font-bold text-violet-700">
              {pending.length} pending
            </span>
          </div>
          {pending.length === 0 ? (
            <div className="rounded-2xl bg-slate-50 py-8 text-center dark:bg-slate-800/50">
              <Bot className="mx-auto h-8 w-8 text-slate-300" />
              <p className="mt-2 text-sm font-bold">No suggestions awaiting review</p>
            </div>
          ) : (
            <div className="space-y-3">
              {pending.map((suggestion) => (
                <article
                  key={suggestion.id}
                  className="rounded-2xl border border-violet-200 bg-violet-50/40 p-4 dark:border-violet-500/20 dark:bg-violet-500/5"
                >
                  <div className="flex flex-col gap-4 sm:flex-row sm:items-start">
                    <div className="min-w-0 flex-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <h4 className="font-black">{suggestion.suggestedName}</h4>
                        <span className="rounded-full bg-white px-2 py-0.5 text-[10px] font-black text-violet-700">
                          {Math.round(suggestion.confidenceScore * 100)}% confidence
                        </span>
                        <span
                          className={`rounded-full px-2 py-0.5 text-[10px] font-black ${
                            suggestion.matchType === "EXISTING"
                              ? "bg-blue-100 text-blue-700"
                              : "bg-emerald-100 text-emerald-700"
                          }`}
                        >
                          {suggestion.matchType === "EXISTING"
                            ? `Existing · ${
                                suggestion.matchedCourseSkillName ||
                                suggestion.suggestedName
                              }`
                            : "New skill"}
                        </span>
                      </div>
                      <p className="mt-1 text-sm text-slate-600 dark:text-slate-300">
                        {suggestion.description}
                      </p>
                      <p className="mt-2 text-xs text-slate-500">
                        {suggestion.lessonTitle} · {suggestion.documentTitle}
                      </p>
                    </div>
                    <div className="flex gap-2">
                      <button
                        type="button"
                        disabled={workingId === suggestion.id}
                        onClick={() => void accept(suggestion)}
                        className="inline-flex items-center gap-1 rounded-xl bg-emerald-600 px-3 py-2 text-xs font-bold text-white disabled:opacity-50"
                      >
                        <Check className="h-4 w-4" /> Accept
                      </button>
                      <button
                        type="button"
                        disabled={workingId === suggestion.id}
                        onClick={() => void reject(suggestion)}
                        className="inline-flex items-center gap-1 rounded-xl border border-rose-200 bg-white px-3 py-2 text-xs font-bold text-rose-600 disabled:opacity-50"
                      >
                        <X className="h-4 w-4" /> Reject
                      </button>
                    </div>
                  </div>
                </article>
              ))}
            </div>
          )}
        </div>
      </section>

      {editor && (
        <div className="fixed inset-0 z-[10000] flex items-center justify-center bg-slate-950/55 p-4 backdrop-blur-sm">
          <form
            onSubmit={save}
            className="max-h-[90vh] w-full max-w-lg overflow-y-auto rounded-[1.75rem] bg-white p-6 shadow-2xl dark:bg-slate-900"
          >
            <div className="flex items-center justify-between">
              <h2 className="text-2xl font-black">
                {editor.id ? "Edit skill" : "Add course skill"}
              </h2>
              <button
                type="button"
                onClick={() => setEditor(null)}
                className="rounded-lg p-2 hover:bg-slate-100 dark:hover:bg-slate-800"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            <label className="mt-6 block">
              <span className="mb-2 block text-sm font-bold">Skill name</span>
              <input
                required
                maxLength={255}
                value={editor.name}
                onChange={(event) => setEditor({ ...editor, name: event.target.value })}
                className="w-full rounded-xl border border-slate-200 px-4 py-3 outline-none focus:border-blue-500 focus:ring-4 focus:ring-blue-500/10 dark:border-slate-700 dark:bg-slate-800"
              />
            </label>
            <label className="mt-4 block">
              <span className="mb-2 block text-sm font-bold">Description</span>
              <textarea
                rows={4}
                value={editor.description}
                onChange={(event) =>
                  setEditor({ ...editor, description: event.target.value })
                }
                className="w-full resize-none rounded-xl border border-slate-200 px-4 py-3 outline-none focus:border-blue-500 focus:ring-4 focus:ring-blue-500/10 dark:border-slate-700 dark:bg-slate-800"
              />
            </label>
            <fieldset className="mt-4">
              <legend className="text-sm font-bold">Lessons covering this skill</legend>
              <p className="mt-1 text-xs text-slate-500">
                Optional. A course skill can appear in multiple lessons and modules.
              </p>
              <div className="mt-3 max-h-56 space-y-3 overflow-y-auto rounded-xl border border-slate-200 p-3 dark:border-slate-700">
                {modules.length === 0 ? (
                  <p className="py-3 text-center text-xs text-slate-500">
                    This course has no lessons yet.
                  </p>
                ) : (
                  modules.map((module) => (
                    <div key={module.id}>
                      <p className="text-xs font-black uppercase tracking-wide text-slate-500">
                        {module.title}
                      </p>
                      {module.lessons.length === 0 ? (
                        <p className="mt-1 text-xs text-slate-400">No lessons</p>
                      ) : (
                        <div className="mt-2 space-y-2">
                          {module.lessons.map((lesson) => {
                            const checked = editor.lessonIds.includes(lesson.id);
                            return (
                              <label
                                key={lesson.id}
                                className="flex cursor-pointer items-center gap-2 text-sm"
                              >
                                <input
                                  type="checkbox"
                                  checked={checked}
                                  onChange={() =>
                                    setEditor({
                                      ...editor,
                                      lessonIds: checked
                                        ? editor.lessonIds.filter(
                                            (lessonId) => lessonId !== lesson.id,
                                          )
                                        : [...editor.lessonIds, lesson.id],
                                    })
                                  }
                                  className="h-4 w-4 rounded border-slate-300 text-blue-600"
                                />
                                <span>{lesson.title}</span>
                              </label>
                            );
                          })}
                        </div>
                      )}
                    </div>
                  ))
                )}
              </div>
            </fieldset>
            <button
              type="submit"
              disabled={workingId !== null || !editor.name.trim()}
              className="mt-5 w-full rounded-xl bg-blue-600 px-5 py-3 text-sm font-bold text-white disabled:opacity-50"
            >
              {workingId !== null ? "Saving..." : "Save skill"}
            </button>
          </form>
        </div>
      )}
    </>
  );
}
