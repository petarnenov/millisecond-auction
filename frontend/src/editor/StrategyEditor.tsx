import { useEffect, useState } from 'react';
import { CodeEditor } from './CodeEditor';
import { PracticeForm } from './PracticeForm';
import { SaveForm } from './SaveForm';
import { SAMPLE_STRATEGY } from './sampleStrategy';
import { readDraft, writeDraft, type Draft } from './strategyDraft';
import { ValidationPanel } from './ValidationPanel';
import './editor.css';

interface StrategyEditorProps {
  readonly onStarted: (matchId: string) => void;
}

export function StrategyEditor({ onStarted }: StrategyEditorProps) {
  const [draft, setDraft] = useState<Draft>(
    () => readDraft() ?? { name: '', code: SAMPLE_STRATEGY },
  );

  useEffect(() => {
    writeDraft(draft);
  }, [draft]);

  const { name, code, saved } = draft;
  const playableVersionId =
    saved?.name === name && saved.code === code ? saved.versionId : undefined;

  return (
    <>
      <CodeEditor
        initialCode={code}
        onChange={(next) => {
          setDraft((before) => ({ ...before, code: next }));
        }}
      />
      <ValidationPanel code={code} />
      <SaveForm
        name={name}
        code={code}
        onNameChange={(next) => {
          setDraft((before) => ({ ...before, name: next }));
        }}
        savedVersionId={saved?.versionId}
        onSaved={(version) => {
          setDraft((before) => ({ ...before, saved: version }));
        }}
      />
      <PracticeForm
        playableVersionId={playableVersionId}
        savedVersionId={saved?.versionId}
        onVersionGone={(versionId) => {
          setDraft((before) => withoutVersion(before, versionId));
        }}
        onStarted={onStarted}
      />
    </>
  );
}

/** A version saved while the start was running is not the missing one, so it stays. */
function withoutVersion(draft: Draft, versionId: string): Draft {
  return draft.saved?.versionId === versionId
    ? { name: draft.name, code: draft.code }
    : draft;
}
