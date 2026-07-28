import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import {
  ArrowDown,
  ArrowUp,
  BookOpen,
  Check,
  CheckCircle2,
  ChevronDown,
  Circle,
  Download,
  ExternalLink,
  Eye,
  FileText,
  Film,
  LoaderCircle,
  Pencil,
  Plus,
  RotateCcw,
  Send,
  Trash2,
  UploadCloud,
  X,
} from "lucide-react";
import { toast } from "sonner";
import { documentApi } from "../../services/documentApi";
import { getCurrentUserId } from "../../services/apiClient";
import {
  getLearningErrorMessage,
  learningApi,
  type CourseLesson,
  type CourseLessonInput,
  type CourseModule,
  type CourseProgress,
  type LessonContentType,
} from "../../services/learningApi";
import type { DocumentListItemResponse } from "../../types/documents/types";

type Props = {
  courseId: number;
  isTeacher: boolean;
};

const emptyLesson: CourseLessonInput = {
  title: "",
  description: "",
  contentType: "DOCUMENT",
};

const isVideoFile = (fileType?: string | null) =>
  !!fileType?.toLowerCase().startsWith("video/");

const controlClass =
  "w-full rounded-xl border border-slate-200 bg-white px-4 py-3 text-sm outline-none transition focus:border-blue-500 focus:ring-4 focus:ring-blue-500/10 dark:border-slate-700 dark:bg-slate-800";

export function CourseContentPanel({ courseId, isTeacher }: Props) {
  const [modules, setModules] = useState<CourseModule[]>([]);
  const [documents, setDocuments] = useState<DocumentListItemResponse[]>([]);
  const [progress, setProgress] = useState<CourseProgress | null>(null);
  const [selectedLessonId, setSelectedLessonId] = useState<number | null>(null);
  const [loading, setLoading] = useState(true);
  const [working, setWorking] = useState(false);
  const [uploadingFile, setUploadingFile] = useState(false);
  const [openModuleId, setOpenModuleId] = useState<number | null>(null);
  const [moduleDialog, setModuleDialog] = useState<{
    id?: number;
    title: string;
    description: string;
  } | null>(null);
  const [lessonDialog, setLessonDialog] = useState<{
    moduleId: number;
    lessonId?: number;
    value: CourseLessonInput;
  } | null>(null);
  const [previewLesson, setPreviewLesson] = useState<CourseLesson | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const contentRequest = learningApi.getCourseContent(courseId);
      const progressRequest = isTeacher
        ? Promise.resolve(null)
        : learningApi.getCourseProgress(courseId);
      const documentRequest = isTeacher
        ? documentApi.getDocuments({ page: 0, size: 100 })
        : Promise.resolve(null);
      const [contentResult, progressResult, documentResult] = await Promise.all([
        contentRequest,
        progressRequest,
        documentRequest,
      ]);
      const content = contentResult.data || [];
      setModules(content);
      if (progressResult) setProgress(progressResult.data);
      if (documentResult) {
        const currentUserId = getCurrentUserId();
        setDocuments(
          (documentResult.data.content || []).filter(
            (document) => !currentUserId || document.userId === currentUserId,
          ),
        );
      }
      const firstLesson = content.flatMap((module) => module.lessons)[0];
      setSelectedLessonId((current) => current ?? firstLesson?.id ?? null);
      setOpenModuleId((current) => current ?? content[0]?.id ?? null);
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to load course content."));
    } finally {
      setLoading(false);
    }
  }, [courseId, isTeacher]);

  useEffect(() => {
    void load();
  }, [load]);

  const lessons = useMemo(
    () => modules.flatMap((module) => module.lessons),
    [modules],
  );
  const aiProcessableDocuments = useMemo(
    () => documents.filter((document) => document.processStatus !== "STORED_ONLY"),
    [documents],
  );
  const selectedLesson =
    lessons.find((lesson) => lesson.id === selectedLessonId) || lessons[0] || null;

  const saveModule = async (event: FormEvent) => {
    event.preventDefault();
    if (!moduleDialog) return;
    setWorking(true);
    try {
      if (moduleDialog.id) {
        await learningApi.updateModule(courseId, moduleDialog.id, {
          title: moduleDialog.title.trim(),
          description: moduleDialog.description.trim(),
        });
      } else {
        await learningApi.createModule(courseId, {
          title: moduleDialog.title.trim(),
          description: moduleDialog.description.trim(),
        });
      }
      toast.success(moduleDialog.id ? "Module updated." : "Module created.");
      setModuleDialog(null);
      await load();
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to save module."));
    } finally {
      setWorking(false);
    }
  };

  const saveLesson = async (event: FormEvent) => {
    event.preventDefault();
    if (!lessonDialog) return;
    setWorking(true);
    try {
      const value = {
        title: lessonDialog.value.title.trim(),
        description: lessonDialog.value.description?.trim(),
        contentType: lessonDialog.value.contentType,
        documentId: lessonDialog.value.documentId,
      };
      if (lessonDialog.lessonId) {
        await learningApi.updateLesson(
          courseId,
          lessonDialog.moduleId,
          lessonDialog.lessonId,
          value,
        );
      } else {
        await learningApi.createLesson(courseId, lessonDialog.moduleId, value);
      }
      toast.success(lessonDialog.lessonId ? "Lesson updated." : "Lesson created.");
      setLessonDialog(null);
      await load();
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to save lesson."));
    } finally {
      setWorking(false);
    }
  };

  const uploadLessonFile = async (file: File) => {
    if (!lessonDialog) return;
    setUploadingFile(true);
    try {
      const { data } = await documentApi.uploadDocument({
        file,
        title: file.name.replace(/\.[^.]+$/, ""),
        documentType:
          lessonDialog.value.contentType === "VIDEO" ? "COURSE_VIDEO" : "COURSE_DOCUMENT",
        visibility: "PRIVATE",
      });
      setLessonDialog((current) =>
        current
          ? {
              ...current,
              value: {
                ...current.value,
                contentType: isVideoFile(data.fileType) ? "VIDEO" : "DOCUMENT",
                documentId: data.id,
              },
            }
          : current,
      );
      const { data: page } = await documentApi.getDocuments({ page: 0, size: 100 });
      const currentUserId = getCurrentUserId();
      setDocuments(
        (page.content || []).filter(
          (document) => !currentUserId || document.userId === currentUserId,
        ),
      );
      toast.success("File uploaded and selected.");
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to upload file."));
    } finally {
      setUploadingFile(false);
    }
  };

  const removeModule = async (module: CourseModule) => {
    if (!window.confirm(`Delete "${module.title}" and all of its lessons?`)) return;
    setWorking(true);
    try {
      await learningApi.deleteModule(courseId, module.id);
      toast.success("Module deleted.");
      await load();
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to delete module."));
    } finally {
      setWorking(false);
    }
  };

  const removeLesson = async (moduleId: number, lesson: CourseLesson) => {
    if (!window.confirm(`Delete lesson "${lesson.title}"?`)) return;
    setWorking(true);
    try {
      await learningApi.deleteLesson(courseId, moduleId, lesson.id);
      if (selectedLessonId === lesson.id) setSelectedLessonId(null);
      toast.success("Lesson deleted.");
      await load();
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to delete lesson."));
    } finally {
      setWorking(false);
    }
  };

  const moveModule = async (module: CourseModule, direction: -1 | 1) => {
    const position = module.position + direction;
    if (position < 1 || position > modules.length) return;
    setWorking(true);
    try {
      const { data } = await learningApi.moveModule(courseId, module.id, position);
      setModules(data);
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to reorder module."));
    } finally {
      setWorking(false);
    }
  };

  const moveLesson = async (
    module: CourseModule,
    lesson: CourseLesson,
    direction: -1 | 1,
  ) => {
    const position = lesson.position + direction;
    if (position < 1 || position > module.lessons.length) return;
    setWorking(true);
    try {
      const { data } = await learningApi.moveLesson(
        courseId,
        module.id,
        lesson.id,
        position,
      );
      setModules((current) =>
        current.map((item) => (item.id === module.id ? data : item)),
      );
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to reorder lesson."));
    } finally {
      setWorking(false);
    }
  };

  const togglePublish = async (moduleId: number, lesson: CourseLesson) => {
    setWorking(true);
    try {
      const { data } = await learningApi.updateLessonStatus(
        courseId,
        moduleId,
        lesson.id,
        lesson.status === "PUBLISHED" ? "DRAFT" : "PUBLISHED",
      );
      setModules((current) =>
        current.map((module) =>
          module.id === moduleId
            ? {
                ...module,
                lessons: module.lessons.map((item) =>
                  item.id === lesson.id ? data : item,
                ),
              }
            : module,
        ),
      );
      toast.success(data.status === "PUBLISHED" ? "Lesson published." : "Lesson moved to draft.");
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to update lesson status."));
    } finally {
      setWorking(false);
    }
  };

  const retrySkillExtraction = async (
    moduleId: number,
    lesson: CourseLesson,
  ) => {
    setWorking(true);
    try {
      await learningApi.retryLessonSkillExtraction(
        courseId,
        moduleId,
        lesson.id,
      );
      toast.success("Skill extraction retry started.");
      await load();
    } catch (error) {
      toast.error(
        getLearningErrorMessage(error, "Unable to retry skill extraction."),
      );
    } finally {
      setWorking(false);
    }
  };

  const toggleCompletion = async (lesson: CourseLesson) => {
    setWorking(true);
    try {
      const { data } = lesson.completed
        ? await learningApi.markLessonIncomplete(lesson.id)
        : await learningApi.completeLesson(lesson.id);
      setProgress(data);
      setModules((current) =>
        current.map((module) => ({
          ...module,
          lessons: module.lessons.map((item) =>
            item.id === lesson.id
              ? {
                  ...item,
                  completed: !item.completed,
                  completedAt: item.completed ? null : new Date().toISOString(),
                }
              : item,
          ),
        })),
      );
    } catch (error) {
      toast.error(getLearningErrorMessage(error, "Unable to update progress."));
    } finally {
      setWorking(false);
    }
  };

  if (loading) {
    return (
      <div className="flex min-h-72 items-center justify-center rounded-[1.75rem] border border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900">
        <LoaderCircle className="h-8 w-8 animate-spin text-blue-600" />
      </div>
    );
  }

  if (isTeacher) {
    return (
      <>
        <div className="rounded-[1.75rem] border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <p className="text-sm font-bold text-blue-600">Curriculum builder</p>
              <h2 className="mt-1 text-xl font-black">Modules and lessons</h2>
              <p className="mt-1 text-sm text-slate-500">
                Draft lessons are hidden from students until you publish them.
              </p>
            </div>
            <button
              type="button"
              onClick={() => setModuleDialog({ title: "", description: "" })}
              className="inline-flex items-center gap-2 rounded-xl bg-blue-600 px-4 py-2.5 text-sm font-bold text-white"
            >
              <Plus className="h-4 w-4" /> Add module
            </button>
          </div>

          {modules.length === 0 ? (
            <div className="mt-6 rounded-2xl border border-dashed border-slate-300 py-14 text-center dark:border-slate-700">
              <BookOpen className="mx-auto h-10 w-10 text-slate-300" />
              <h3 className="mt-3 font-bold">Start with your first module</h3>
              <p className="mt-1 text-sm text-slate-500">
                Organize related lessons into clear learning sections.
              </p>
            </div>
          ) : (
            <div className="mt-6 space-y-4">
              {modules.map((module, moduleIndex) => (
                <div
                  key={module.id}
                  className="overflow-hidden rounded-2xl border border-slate-200 dark:border-slate-700"
                >
                  <div className="flex items-start gap-3 bg-slate-50 p-4 dark:bg-slate-800/70">
                    <button
                      type="button"
                      onClick={() =>
                        setOpenModuleId(openModuleId === module.id ? null : module.id)
                      }
                      className="mt-0.5 rounded-lg p-1 hover:bg-slate-200 dark:hover:bg-slate-700"
                    >
                      <ChevronDown
                        className={`h-5 w-5 transition ${
                          openModuleId === module.id ? "" : "-rotate-90"
                        }`}
                      />
                    </button>
                    <div className="min-w-0 flex-1">
                      <p className="text-xs font-bold uppercase tracking-wide text-blue-600">
                        Module {module.position}
                      </p>
                      <h3 className="truncate font-black">{module.title}</h3>
                      {module.description && (
                        <p className="mt-1 line-clamp-1 text-sm text-slate-500">
                          {module.description}
                        </p>
                      )}
                    </div>
                    <div className="flex items-center gap-1">
                      <IconButton
                        label="Move up"
                        disabled={working || moduleIndex === 0}
                        onClick={() => void moveModule(module, -1)}
                        icon={ArrowUp}
                      />
                      <IconButton
                        label="Move down"
                        disabled={working || moduleIndex === modules.length - 1}
                        onClick={() => void moveModule(module, 1)}
                        icon={ArrowDown}
                      />
                      <IconButton
                        label="Edit module"
                        onClick={() =>
                          setModuleDialog({
                            id: module.id,
                            title: module.title,
                            description: module.description || "",
                          })
                        }
                        icon={Pencil}
                      />
                      <IconButton
                        label="Delete module"
                        onClick={() => void removeModule(module)}
                        icon={Trash2}
                        danger
                      />
                    </div>
                  </div>

                  {openModuleId === module.id && (
                    <div className="p-4">
                      <div className="space-y-2">
                        {module.lessons.map((lesson, lessonIndex) => (
                          <div
                            key={lesson.id}
                            className="flex items-center gap-3 rounded-xl border border-slate-100 p-3 dark:border-slate-800"
                          >
                            <LessonIcon type={lesson.contentType} />
                            <div className="min-w-0 flex-1">
                              <div className="flex items-center gap-2">
                                <p className="truncate text-sm font-bold">{lesson.title}</p>
                                <span
                                  className={`rounded-full px-2 py-0.5 text-[10px] font-black ${
                                    lesson.status === "PUBLISHED"
                                      ? "bg-emerald-50 text-emerald-700"
                                      : "bg-amber-50 text-amber-700"
                                  }`}
                                >
                                  {lesson.status}
                                </span>
                                {lesson.skillExtractionStatus === "FAILED" && (
                                  <span
                                    title={
                                      lesson.skillExtractionError ||
                                      "Gemini skill extraction failed"
                                    }
                                    className="rounded-full bg-rose-50 px-2 py-0.5 text-[10px] font-black text-rose-700"
                                  >
                                    SKILL AI FAILED
                                  </span>
                                )}
                                {(lesson.skillExtractionStatus === "PENDING" ||
                                  lesson.skillExtractionStatus === "PROCESSING") && (
                                  <span className="rounded-full bg-violet-50 px-2 py-0.5 text-[10px] font-black text-violet-700">
                                    SKILL AI{" "}
                                    {lesson.skillExtractionStatus === "PENDING"
                                      ? "QUEUED"
                                      : "PROCESSING"}
                                  </span>
                                )}
                              </div>
                              <p className="text-xs text-slate-500">
                                Lesson {lesson.position} · {lesson.contentType.replace("_", " ")}
                              </p>
                            </div>
                            <div className="flex items-center gap-1">
                              <IconButton
                                label="View lesson content"
                                onClick={() => setPreviewLesson(lesson)}
                                icon={Eye}
                              />
                              <IconButton
                                label="Move lesson up"
                                disabled={working || lessonIndex === 0}
                                onClick={() => void moveLesson(module, lesson, -1)}
                                icon={ArrowUp}
                              />
                              <IconButton
                                label="Move lesson down"
                                disabled={working || lessonIndex === module.lessons.length - 1}
                                onClick={() => void moveLesson(module, lesson, 1)}
                                icon={ArrowDown}
                              />
                              <IconButton
                                label={lesson.status === "PUBLISHED" ? "Move to draft" : "Publish"}
                                disabled={working}
                                onClick={() => void togglePublish(module.id, lesson)}
                                icon={lesson.status === "PUBLISHED" ? X : Send}
                              />
                              <IconButton
                                label="Edit lesson"
                                onClick={() =>
                                  setLessonDialog({
                                    moduleId: module.id,
                                    lessonId: lesson.id,
                                    value: {
                                      title: lesson.title,
                                      description: lesson.description || "",
                                      contentType:
                                        lesson.contentType === "VIDEO"
                                          ? "VIDEO"
                                          : "DOCUMENT",
                                      documentId: lesson.documentId || undefined,
                                    },
                                  })
                                }
                                icon={Pencil}
                              />
                              {lesson.skillExtractionStatus === "FAILED" && (
                                <IconButton
                                  label={
                                    lesson.skillExtractionError
                                      ? `Retry skill extraction: ${lesson.skillExtractionError}`
                                      : "Retry skill extraction"
                                  }
                                  disabled={working}
                                  onClick={() =>
                                    void retrySkillExtraction(module.id, lesson)
                                  }
                                  icon={RotateCcw}
                                />
                              )}
                              <IconButton
                                label="Delete lesson"
                                onClick={() => void removeLesson(module.id, lesson)}
                                icon={Trash2}
                                danger
                              />
                            </div>
                          </div>
                        ))}
                      </div>
                      <button
                        type="button"
                        onClick={() =>
                          setLessonDialog({
                            moduleId: module.id,
                            value: { ...emptyLesson },
                          })
                        }
                        className="mt-3 inline-flex items-center gap-2 rounded-xl border border-dashed border-blue-300 px-4 py-2 text-sm font-bold text-blue-600 hover:bg-blue-50"
                      >
                        <Plus className="h-4 w-4" /> Add lesson
                      </button>
                    </div>
                  )}
                </div>
              ))}
            </div>
          )}
        </div>

        {moduleDialog && (
          <Modal title={moduleDialog.id ? "Edit module" : "Create module"} onClose={() => setModuleDialog(null)}>
            <form onSubmit={saveModule} className="space-y-4">
              <Field label="Module title">
                <input
                  required
                  maxLength={255}
                  value={moduleDialog.title}
                  onChange={(event) =>
                    setModuleDialog({ ...moduleDialog, title: event.target.value })
                  }
                  className={controlClass}
                />
              </Field>
              <Field label="Description">
                <textarea
                  rows={4}
                  value={moduleDialog.description}
                  onChange={(event) =>
                    setModuleDialog({ ...moduleDialog, description: event.target.value })
                  }
                  className={`${controlClass} resize-none`}
                />
              </Field>
              <SubmitButton working={working} />
            </form>
          </Modal>
        )}

        {lessonDialog && (
          <Modal title={lessonDialog.lessonId ? "Edit lesson" : "Create lesson"} onClose={() => setLessonDialog(null)}>
            <form onSubmit={saveLesson} className="space-y-4">
              <Field label="Lesson title">
                <input
                  required
                  maxLength={255}
                  value={lessonDialog.value.title}
                  onChange={(event) =>
                    setLessonDialog({
                      ...lessonDialog,
                      value: { ...lessonDialog.value, title: event.target.value },
                    })
                  }
                  className={controlClass}
                />
              </Field>
              <Field label="Description">
                <textarea
                  rows={2}
                  value={lessonDialog.value.description}
                  onChange={(event) =>
                    setLessonDialog({
                      ...lessonDialog,
                      value: { ...lessonDialog.value, description: event.target.value },
                    })
                  }
                  className={`${controlClass} resize-none`}
                />
              </Field>
              <Field label="AI-processable lesson file">
                <select
                  required
                  value={lessonDialog.value.documentId || ""}
                  onChange={(event) => {
                    const documentId = Number(event.target.value) || undefined;
                    const selectedDocument = aiProcessableDocuments.find(
                      (document) => document.id === documentId,
                    );
                    setLessonDialog({
                      ...lessonDialog,
                      value: {
                        ...lessonDialog.value,
                        contentType: isVideoFile(selectedDocument?.fileType)
                          ? "VIDEO"
                          : "DOCUMENT",
                        documentId,
                      },
                    });
                  }}
                  className={controlClass}
                >
                  <option value="">Select an uploaded file</option>
                  {aiProcessableDocuments.map((document) => (
                    <option key={document.id} value={document.id}>
                      {document.title}
                    </option>
                  ))}
                </select>
                <FileUploader
                  accept=".doc,.docx,.txt,.pdf,.ppt,.pptx,.xls,.xlsx,image/*,video/*,audio/*"
                  uploading={uploadingFile}
                  label="Upload file from computer"
                  onFile={uploadLessonFile}
                />
                <p className="mt-2 text-xs text-slate-500">
                  Supports Word, TXT, PDF, PowerPoint, images, video, audio and Excel.
                </p>
                {aiProcessableDocuments.length === 0 && (
                  <p className="mt-2 text-xs text-amber-600">
                    Your library has no AI-processable files yet. Upload one here to select it.
                  </p>
                )}
              </Field>
              <SubmitButton working={working} />
            </form>
          </Modal>
        )}

        {previewLesson && (
          <Modal title={previewLesson.title} onClose={() => setPreviewLesson(null)}>
            {previewLesson.description && (
              <p className="mb-5 text-sm leading-6 text-slate-500">
                {previewLesson.description}
              </p>
            )}
            {previewLesson.contentType === "TEXT" && (
              <div className="whitespace-pre-wrap rounded-2xl bg-slate-50 p-5 text-sm leading-7 dark:bg-slate-800">
                {previewLesson.contentText}
              </div>
            )}
            {previewLesson.contentType === "VIDEO_LINK" && (
              <a
                href={previewLesson.resourceUrl || "#"}
                target="_blank"
                rel="noreferrer"
                className="flex items-center gap-3 rounded-2xl bg-blue-50 p-5 font-bold text-blue-700"
              >
                <Film className="h-6 w-6" /> Mở video liên kết
                <ExternalLink className="ml-auto h-5 w-5" />
              </a>
            )}
            {previewLesson.contentType === "VIDEO" && previewLesson.documentId && (
              <AuthenticatedVideo
                documentId={previewLesson.documentId}
                title={previewLesson.documentTitle || previewLesson.title}
              />
            )}
            {previewLesson.contentType === "DOCUMENT" && (
              <button
                type="button"
                disabled={!previewLesson.documentId}
                onClick={() =>
                  previewLesson.documentId &&
                  void openDocument(previewLesson.documentId)
                }
                className="flex w-full items-center gap-3 rounded-2xl bg-violet-50 p-5 text-left font-bold text-violet-700 disabled:opacity-50"
              >
                <FileText className="h-7 w-7" />
                {previewLesson.documentTitle || "Tài liệu đã lưu"}
                <ExternalLink className="ml-auto h-5 w-5" />
              </button>
            )}
          </Modal>
        )}
      </>
    );
  }

  return (
    <div className="grid overflow-hidden rounded-[1.75rem] border border-slate-200 bg-white shadow-sm dark:border-slate-800 dark:bg-slate-900 lg:grid-cols-[320px_1fr]">
      <aside className="border-b border-slate-200 bg-slate-50/70 p-5 dark:border-slate-800 dark:bg-slate-950/30 lg:border-b-0 lg:border-r">
        <div className="mb-5">
          <div className="flex items-center justify-between text-sm">
            <span className="font-bold">Course progress</span>
            <span className="font-black text-blue-600">
              {progress?.completionPercentage || 0}%
            </span>
          </div>
          <div className="mt-2 h-2 overflow-hidden rounded-full bg-slate-200 dark:bg-slate-700">
            <div
              className="h-full rounded-full bg-blue-600 transition-all"
              style={{ width: `${progress?.completionPercentage || 0}%` }}
            />
          </div>
          <p className="mt-2 text-xs text-slate-500">
            {progress?.completedLessons || 0} of {progress?.totalPublishedLessons || 0} lessons completed
          </p>
        </div>
        <div className="space-y-3">
          {modules.map((module) => (
            <div key={module.id}>
              <p className="mb-2 text-xs font-black uppercase tracking-wide text-slate-500">
                {module.position}. {module.title}
              </p>
              <div className="space-y-1">
                {module.lessons.map((lesson) => (
                  <button
                    key={lesson.id}
                    type="button"
                    onClick={() => setSelectedLessonId(lesson.id)}
                    className={`flex w-full items-center gap-3 rounded-xl px-3 py-2.5 text-left text-sm transition ${
                      selectedLesson?.id === lesson.id
                        ? "bg-blue-600 font-bold text-white"
                        : "hover:bg-white dark:hover:bg-slate-800"
                    }`}
                  >
                    {lesson.completed ? (
                      <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-400" />
                    ) : (
                      <Circle className="h-4 w-4 shrink-0 opacity-50" />
                    )}
                    <span className="line-clamp-2">{lesson.title}</span>
                  </button>
                ))}
              </div>
            </div>
          ))}
        </div>
      </aside>

      <main className="min-h-[460px] p-6 md:p-8">
        {selectedLesson ? (
          <>
            <div className="flex flex-wrap items-start justify-between gap-4">
              <div>
                <p className="text-sm font-bold text-blue-600">
                  Lesson {selectedLesson.position}
                </p>
                <h2 className="mt-1 text-2xl font-black">{selectedLesson.title}</h2>
                {selectedLesson.description && (
                  <p className="mt-2 text-sm text-slate-500">{selectedLesson.description}</p>
                )}
              </div>
              <button
                type="button"
                disabled={working}
                onClick={() => void toggleCompletion(selectedLesson)}
                className={`inline-flex items-center gap-2 rounded-xl px-4 py-2.5 text-sm font-bold disabled:opacity-50 ${
                  selectedLesson.completed
                    ? "bg-emerald-50 text-emerald-700"
                    : "bg-blue-600 text-white"
                }`}
              >
                {selectedLesson.completed ? (
                  <CheckCircle2 className="h-4 w-4" />
                ) : (
                  <Check className="h-4 w-4" />
                )}
                {selectedLesson.completed ? "Completed" : "Mark complete"}
              </button>
            </div>
            <div className="mt-7 border-t border-slate-100 pt-7 dark:border-slate-800">
              {selectedLesson.contentType === "TEXT" && (
                <div className="whitespace-pre-wrap text-[15px] leading-7 text-slate-700 dark:text-slate-200">
                  {selectedLesson.contentText}
                </div>
              )}
              {selectedLesson.contentType === "VIDEO_LINK" && (
                <a
                  href={selectedLesson.resourceUrl || "#"}
                  target="_blank"
                  rel="noreferrer"
                  className="flex items-center gap-4 rounded-2xl border border-blue-200 bg-blue-50 p-5 text-blue-700 hover:bg-blue-100 dark:border-blue-500/20 dark:bg-blue-500/10"
                >
                  <Film className="h-8 w-8" />
                  <div className="flex-1">
                    <p className="font-black">Open video lesson</p>
                    <p className="mt-1 break-all text-xs opacity-75">
                      {selectedLesson.resourceUrl}
                    </p>
                  </div>
                  <ExternalLink className="h-5 w-5" />
                </a>
              )}
              {selectedLesson.contentType === "VIDEO" &&
                selectedLesson.documentId && (
                  <AuthenticatedVideo
                    documentId={selectedLesson.documentId}
                    title={selectedLesson.documentTitle || selectedLesson.title}
                  />
                )}
              {selectedLesson.contentType === "DOCUMENT" && (
                selectedLesson.documentId && (
                  <AutomaticDocumentViewer
                    documentId={selectedLesson.documentId}
                    title={selectedLesson.documentTitle || selectedLesson.title}
                    fileType={selectedLesson.documentFileType || ""}
                    initialStatus={selectedLesson.documentProcessStatus || "UPLOADED"}
                  />
                )
              )}
            </div>
          </>
        ) : (
          <div className="flex h-full min-h-96 items-center justify-center text-center">
            <div>
              <BookOpen className="mx-auto h-12 w-12 text-slate-300" />
              <h2 className="mt-4 text-xl font-black">No published lessons yet</h2>
              <p className="mt-1 text-sm text-slate-500">
                Your teacher is still preparing the course content.
              </p>
            </div>
          </div>
        )}
      </main>
    </div>
  );
}

function LessonIcon({ type }: { type: LessonContentType }) {
  const Icon =
    type === "VIDEO_LINK" || type === "VIDEO"
      ? Film
      : type === "DOCUMENT"
        ? FileText
        : BookOpen;
  return (
    <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-blue-50 text-blue-600 dark:bg-blue-500/10">
      <Icon className="h-4 w-4" />
    </div>
  );
}

function AutomaticDocumentViewer({
  documentId,
  title,
  fileType,
  initialStatus,
}: {
  documentId: number;
  title: string;
  fileType: string;
  initialStatus: "UPLOADED" | "STORED_ONLY" | "PROCESSING" | "PROCESSED" | "FAILED";
}) {
  const [url, setUrl] = useState("");
  const [text, setText] = useState("");
  const [status, setStatus] = useState(initialStatus);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const normalizedType = fileType.toLowerCase();
  const isOffice =
    normalizedType.includes("wordprocessing") ||
    normalizedType.includes("msword") ||
    normalizedType.includes("spreadsheet") ||
    normalizedType.includes("excel") ||
    normalizedType.includes("presentation") ||
    normalizedType.includes("powerpoint");

  useEffect(() => {
    let active = true;
    let objectUrl = "";
    let timer: number | undefined;

    const load = async () => {
      try {
        setLoading(true);
        setError("");
        if (isOffice) {
          const { data } = await documentApi.getDocumentTextPreview(documentId);
          if (!active) return;
          setStatus(data.processStatus);
          setText(data.content || "");
          if (
            (data.processStatus === "PROCESSING" ||
              data.processStatus === "UPLOADED") &&
            !data.content
          ) {
            timer = window.setTimeout(() => void load(), 4000);
          }
        } else if (status === "STORED_ONLY") {
          // Storage-only formats are intentionally not rendered inline.
        } else {
          const { data } = await documentApi.getDocumentFile(documentId);
          if (!active) return;
          if (normalizedType.startsWith("text/")) {
            setText(await data.text());
          } else {
            objectUrl = URL.createObjectURL(data);
            setUrl(objectUrl);
          }
        }
      } catch (reason) {
        if (active) {
          setError(getLearningErrorMessage(reason, "Không thể hiển thị tài liệu."));
        }
      } finally {
        if (active) setLoading(false);
      }
    };

    void load();
    return () => {
      active = false;
      if (timer) window.clearTimeout(timer);
      if (objectUrl) URL.revokeObjectURL(objectUrl);
    };
  }, [documentId, isOffice, normalizedType, status]);

  const download = async () => {
    try {
      const { data } = await documentApi.downloadDocument(documentId);
      const downloadUrl = URL.createObjectURL(data);
      const link = document.createElement("a");
      link.href = downloadUrl;
      link.download = title;
      link.click();
      window.setTimeout(() => URL.revokeObjectURL(downloadUrl), 30_000);
    } catch (reason) {
      toast.error(getLearningErrorMessage(reason, "Không thể tải tài liệu."));
    }
  };

  if (loading && !text && !url) {
    return (
      <div className="flex min-h-72 flex-col items-center justify-center rounded-2xl bg-slate-50 text-center dark:bg-slate-800/50">
        <LoaderCircle className="h-8 w-8 animate-spin text-blue-600" />
        <p className="mt-3 font-bold">Đang mở {title}</p>
        {isOffice && status === "PROCESSING" && (
          <p className="mt-1 text-xs text-slate-500">
            Hệ thống đang trích xuất nội dung, bản xem trước sẽ tự xuất hiện.
          </p>
        )}
      </div>
    );
  }

  if (error) {
    return (
      <div className="rounded-2xl border border-rose-200 bg-rose-50 p-5 text-sm text-rose-700">
        <p className="font-bold">{error}</p>
        <button onClick={() => void download()} className="mt-3 rounded-xl bg-white px-4 py-2 font-bold">
          <Download className="mr-2 inline h-4 w-4" /> Tải bản gốc
        </button>
      </div>
    );
  }

  if (text) {
    return (
      <div>
        <div className="mb-3 flex items-center justify-between gap-3">
          <p className="font-black">{title}</p>
          <button onClick={() => void download()} className="rounded-xl border px-3 py-2 text-xs font-bold">
            <Download className="mr-1 inline h-4 w-4" /> Tải bản gốc
          </button>
        </div>
        <div className="max-h-[70vh] overflow-y-auto whitespace-pre-wrap rounded-2xl border bg-white p-6 text-sm leading-7 dark:bg-slate-950">
          {text}
        </div>
      </div>
    );
  }

  if (status === "STORED_ONLY" || (isOffice && status === "FAILED")) {
    return (
      <div className="rounded-2xl border border-slate-200 bg-slate-50 p-6 text-center">
        <FileText className="mx-auto h-10 w-10 text-slate-400" />
        <p className="mt-3 font-black">{title}</p>
        <p className="mt-1 text-sm text-slate-500">
          Định dạng này không có bản xem trước trong hệ thống.
        </p>
        <button onClick={() => void download()} className="mt-4 rounded-xl bg-blue-600 px-4 py-2.5 text-sm font-bold text-white">
          <Download className="mr-2 inline h-4 w-4" /> Tải tài liệu
        </button>
      </div>
    );
  }

  if (normalizedType.startsWith("image/")) {
    return <img src={url} alt={title} className="mx-auto max-h-[75vh] rounded-2xl object-contain" />;
  }
  if (normalizedType.startsWith("audio/")) {
    return <audio src={url} controls autoPlay className="w-full" />;
  }
  if (normalizedType.includes("pdf")) {
    return <iframe src={url} title={title} className="h-[75vh] w-full rounded-2xl border" />;
  }
  return <object data={url} type={fileType || undefined} className="h-[75vh] w-full rounded-2xl border" aria-label={title} />;
}

async function openDocument(documentId: number) {
  const previewWindow = window.open("", "_blank");
  try {
    const { data } = await documentApi.getDocumentFile(documentId);
    const url = URL.createObjectURL(data);
    if (previewWindow) {
      previewWindow.opener = null;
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
    toast.error(getLearningErrorMessage(error, "Unable to open document."));
  }
}

function AuthenticatedVideo({
  documentId,
  title,
}: {
  documentId: number;
  title: string;
}) {
  const [url, setUrl] = useState("");
  const [error, setError] = useState("");

  useEffect(() => {
    let objectUrl = "";
    let active = true;
    documentApi
      .getDocumentFile(documentId)
      .then(({ data }) => {
        if (!active) return;
        objectUrl = URL.createObjectURL(data);
        setUrl(objectUrl);
      })
      .catch((reason) => {
        if (active) {
          setError(getLearningErrorMessage(reason, "Unable to load video."));
        }
      });
    return () => {
      active = false;
      if (objectUrl) URL.revokeObjectURL(objectUrl);
    };
  }, [documentId]);

  if (error) {
    return (
      <div className="rounded-2xl border border-rose-200 bg-rose-50 p-5 text-sm font-semibold text-rose-700">
        {error}
      </div>
    );
  }

  if (!url) {
    return (
      <div className="flex aspect-video items-center justify-center rounded-2xl bg-slate-950">
        <LoaderCircle className="h-8 w-8 animate-spin text-white" />
      </div>
    );
  }

  return (
    <video
      src={url}
      title={title}
      controls
      preload="metadata"
      className="aspect-video w-full rounded-2xl bg-black"
    >
      Your browser does not support video playback.
    </video>
  );
}

function FileUploader({
  accept,
  label,
  uploading,
  onFile,
}: {
  accept: string;
  label: string;
  uploading: boolean;
  onFile: (file: File) => void | Promise<void>;
}) {
  return (
    <label className="mt-3 flex cursor-pointer items-center justify-center gap-2 rounded-xl border border-dashed border-blue-300 px-4 py-3 text-sm font-bold text-blue-600 hover:bg-blue-50">
      {uploading ? (
        <LoaderCircle className="h-4 w-4 animate-spin" />
      ) : (
        <UploadCloud className="h-4 w-4" />
      )}
      {uploading ? "Uploading..." : label}
      <input
        type="file"
        accept={accept}
        disabled={uploading}
        className="hidden"
        onChange={(event) => {
          const file = event.target.files?.[0];
          if (file) void onFile(file);
          event.target.value = "";
        }}
      />
    </label>
  );
}

function IconButton({
  label,
  icon: Icon,
  danger,
  ...props
}: {
  label: string;
  icon: typeof Pencil;
  danger?: boolean;
} & React.ButtonHTMLAttributes<HTMLButtonElement>) {
  return (
    <button
      type="button"
      title={label}
      {...props}
      className={`rounded-lg p-2 disabled:opacity-30 ${
        danger
          ? "text-rose-500 hover:bg-rose-50"
          : "text-slate-500 hover:bg-slate-200 dark:hover:bg-slate-700"
      }`}
    >
      <Icon className="h-4 w-4" />
    </button>
  );
}

function Modal({
  title,
  onClose,
  children,
}: {
  title: string;
  onClose: () => void;
  children: React.ReactNode;
}) {
  return (
    <div className="fixed inset-0 z-[10000] flex items-center justify-center bg-slate-950/55 p-4 backdrop-blur-sm">
      <div className="max-h-[92vh] w-full max-w-xl overflow-y-auto rounded-[1.75rem] bg-white p-6 shadow-2xl dark:bg-slate-900">
        <div className="mb-6 flex items-center justify-between">
          <h2 className="text-2xl font-black">{title}</h2>
          <button type="button" onClick={onClose} className="rounded-lg p-2 hover:bg-slate-100 dark:hover:bg-slate-800">
            <X className="h-5 w-5" />
          </button>
        </div>
        {children}
      </div>
    </div>
  );
}

function Field({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <label className="block">
      <span className="mb-2 block text-sm font-bold">{label}</span>
      {children}
    </label>
  );
}

function SubmitButton({ working }: { working: boolean }) {
  return (
    <button
      type="submit"
      disabled={working}
      className="w-full rounded-xl bg-blue-600 px-5 py-3 text-sm font-bold text-white disabled:opacity-50"
    >
      {working ? "Saving..." : "Save"}
    </button>
  );
}
