import type {
  AiStatus as UiAiStatus,
  DocumentStatus as UiDocumentStatus,
} from "../../constants/documentStatus";

export type ProcessStatus =
  | "UPLOADED"
  | "STORED_ONLY"
  | "PROCESSING"
  | "PROCESSED"
  | "FAILED";
export type BackendDocumentStatus = "ACTIVE" | "DELETED";

export interface DocumentResponse {
  id: number;
  title: string;
  description: string;
  tags: string;
  status: BackendDocumentStatus;
  processStatus: ProcessStatus;
  userId: number;
  categoryId: number;
  categoryName: string;

  folderId?: number | null;
  folderName?: string | null;

  cloudFileId: number;
  fileName: string;
  originalName: string;
  fileUrl: string;
  fileType: string;
  fileSize: number;
  storageProvider: string;
  createdAt: string;
  updatedAt: string;
  processedAt: string;
  processErrorMessage: string;
  chunkCount: number;

  isTrashed: boolean;
  trashedAt: string | null;
  deleteAfter: string | null;
  trashedBy: number | null;
}

export interface DocumentListItemResponse extends DocumentResponse {
  name: string;
  type: string;
  documentStatus: UiDocumentStatus;
  aiStatus: UiAiStatus;
  uploadedAt: string;
  folder: string;
}

export interface PageDocumentResponse {
  content: DocumentListItemResponse[];
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
  numberOfElements: number;
  size: number;
}
