import { field, hasText } from '../api/http';

export interface SavedVersion {
  readonly name: string;
  readonly code: string;
  readonly versionId: string;
}

export interface Draft {
  readonly name: string;
  readonly code: string;
  readonly saved?: SavedVersion;
}

const KEY = 'strategyDraft';

/** A refused storage or unreadable content means that there is no draft. */
export function readDraft(): Draft | undefined {
  try {
    const stored = window.sessionStorage.getItem(KEY);
    return stored === null ? undefined : toDraft(JSON.parse(stored));
  } catch {
    return undefined;
  }
}

export function writeDraft(draft: Draft): void {
  try {
    window.sessionStorage.setItem(KEY, JSON.stringify(draft));
  } catch {
    // Without storage the page works, but does not keep the draft.
  }
}

function toDraft(stored: unknown): Draft | undefined {
  if (!hasText(stored, 'name') || !hasText(stored, 'code')) return undefined;
  const { name, code } = stored;
  return { name, code, saved: toSavedVersion(field(stored, 'saved')) };
}

function toSavedVersion(saved: unknown): SavedVersion | undefined {
  return hasText(saved, 'name') &&
    hasText(saved, 'code') &&
    hasText(saved, 'versionId')
    ? { name: saved.name, code: saved.code, versionId: saved.versionId }
    : undefined;
}
