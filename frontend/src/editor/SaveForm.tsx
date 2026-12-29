import { useState, type SubmitEvent } from 'react';
import { saveStrategy, type SaveReply } from '../api/strategyApi';
import type { SavedVersion } from './strategyDraft';
import { useSingleRequest } from './useSingleRequest';

interface SaveFormProps {
  readonly name: string;
  readonly code: string;
  /** The version that the draft holds as saved, also after a later edit. */
  readonly savedVersionId: string | undefined;
  readonly onNameChange: (name: string) => void;
  /** Gets the name and code that were sent, which may no longer be the shown ones. */
  readonly onSaved: (saved: SavedVersion) => void;
}

export function SaveForm({
  name,
  code,
  savedVersionId,
  onNameChange,
  onSaved,
}: SaveFormProps) {
  const { running, run } = useSingleRequest();
  const [reply, setReply] = useState<SaveReply>();

  function save(event: SubmitEvent) {
    event.preventDefault();
    setReply(undefined);
    run(
      () => saveStrategy(name, code),
      (answer) => {
        setReply(answer);
        if (answer.kind === 'ok') {
          onSaved({ name, code, versionId: answer.value.versionId });
        }
      },
    );
  }

  const outdated =
    reply?.kind === 'ok' && reply.value.versionId !== savedVersionId;

  return (
    <form className="panel" aria-label="Save" onSubmit={save}>
      <label>
        Name
        <input
          type="text"
          value={name}
          onChange={(event) => {
            onNameChange(event.target.value);
          }}
        />
      </label>
      <button type="submit" disabled={running}>
        Save
      </button>
      <p role="status">{reply && !outdated && saveText(reply)}</p>
    </form>
  );
}

function saveText(reply: SaveReply): string {
  switch (reply.kind) {
    case 'ok':
      return `Saved as version ${String(reply.value.versionNumber)}.`;
    case 'invalid':
      return 'The strategy was not saved. The name needs 1 to 60 characters without a space at either end. The code may be too long, or one of them contains characters that are not allowed.';
    case 'houseName':
      return 'This name belongs to a house bot. Choose another one.';
    case 'unavailable':
      return 'It is not known whether the strategy was saved. Save again; that can add one more version.';
  }
}
