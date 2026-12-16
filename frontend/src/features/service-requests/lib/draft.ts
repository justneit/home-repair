import type { RequestFormValues } from '@/features/service-requests/lib/request-form';

/**
 * Draft of a new request, kept while the customer moves between steps, pages and sign-in.
 * Text fields live in sessionStorage (this tab only, cleared when it closes); selected files
 * cannot be serialized and are kept in memory, so they survive in-app navigation but not a reload.
 */
export interface RequestDraft {
  clientRequestId: string;
  values: RequestFormValues;
  step: number;
  fileCount: number;
}

const KEY = 'homivo.service-request-draft';
let draftFiles: File[] = [];

export function loadDraft(): RequestDraft | null {
  try {
    const raw = sessionStorage.getItem(KEY);
    if (!raw) return null;
    const draft = JSON.parse(raw) as RequestDraft;
    return typeof draft.clientRequestId === 'string' && draft.values ? draft : null;
  } catch {
    return null;
  }
}

export function saveDraft(draft: RequestDraft) {
  try {
    sessionStorage.setItem(KEY, JSON.stringify(draft));
  } catch {
    // Storage may be full or disabled; the draft then only lives in the open page.
  }
}

export function draftFilesInMemory() {
  return draftFiles;
}

export function keepDraftFiles(files: File[]) {
  draftFiles = files;
}

export function clearDraft() {
  draftFiles = [];
  try {
    sessionStorage.removeItem(KEY);
  } catch {
    // Nothing to clear.
  }
}

export function newClientRequestId() {
  return crypto.randomUUID();
}
