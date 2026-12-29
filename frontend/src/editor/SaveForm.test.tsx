import {
  cleanup,
  fireEvent,
  render,
  screen,
  waitFor,
} from '@testing-library/react';
import { act, useState } from 'react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { SaveForm } from './SaveForm';

const INVALID =
  'The strategy was not saved. The name needs 1 to 60 characters without a space at either end. The code may be too long, or one of them contains characters that are not allowed.';
const HOUSE_NAME = 'This name belongs to a house bot. Choose another one.';
const UNKNOWN =
  'It is not known whether the strategy was saved. Save again; that can add one more version.';

const fetch = vi.fn<() => Promise<Response>>();
const onSaved = vi.fn();
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status });

beforeEach(() => {
  vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', true);
  vi.stubGlobal('fetch', fetch);
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  fetch.mockReset();
  onSaved.mockReset();
});

interface HarnessProps {
  readonly name: string;
  readonly code: string;
}

/** Holds the saved version as the page does. */
function Harness({ name, code }: HarnessProps) {
  const [savedVersionId, setSavedVersionId] = useState<string>();
  return (
    <SaveForm
      name={name}
      code={code}
      savedVersionId={savedVersionId}
      onNameChange={vi.fn()}
      onSaved={(version) => {
        onSaved(version);
        setSavedVersionId(version.versionId);
      }}
    />
  );
}

const form = (name = 'Mine', code = 'code') => (
  <Harness name={name} code={code} />
);
const button = () =>
  screen.getByRole<HTMLButtonElement>('button', { name: 'Save' });
const status = () => screen.getByRole('status').textContent;

test('shows the saved version and hands on what was saved', async () => {
  fetch.mockResolvedValue(json({ versionId: 'v', versionNumber: 3 }, 201));
  render(form());

  fireEvent.click(button());

  await waitFor(() => {
    expect(status()).toBe('Saved as version 3.');
  });
  expect(onSaved).toHaveBeenCalledWith({
    name: 'Mine',
    code: 'code',
    versionId: 'v',
  });
});

test.each([
  [400, INVALID],
  [409, HOUSE_NAME],
  [500, UNKNOWN],
])('tells the outcome of the answer %i', async (code, text) => {
  fetch.mockResolvedValue(json({}, code));
  render(form());

  fireEvent.click(button());

  await waitFor(() => {
    expect(status()).toBe(text);
  });
  expect(onSaved).not.toHaveBeenCalled();
});

test('sends one request on a double click and hands on what was sent', async () => {
  let answer: (response: Response) => void = () => undefined;
  fetch.mockReturnValue(
    new Promise((resolve) => {
      answer = resolve;
    }),
  );
  const view = render(form('Sent', 'sent code'));

  act(() => {
    fireEvent.click(button());
    // Not yet drawn as disabled, so only the request guard stops the second.
    expect(button().disabled).toBe(false);
    fireEvent.click(button());
  });
  view.rerender(form('Shown', 'shown code'));

  expect(fetch).toHaveBeenCalledOnce();
  expect(button().disabled).toBe(true);
  act(() => {
    answer(json({ versionId: 'v', versionNumber: 1 }, 201));
  });
  await waitFor(() => {
    expect(button().disabled).toBe(false);
  });
  expect(onSaved).toHaveBeenCalledWith({
    name: 'Sent',
    code: 'sent code',
    versionId: 'v',
  });
});

test('ignores an answer that arrives after unmount', async () => {
  let answer: (response: Response) => void = () => undefined;
  fetch.mockReturnValue(
    new Promise((resolve) => {
      answer = resolve;
    }),
  );
  const view = render(form());
  fireEvent.click(button());

  view.unmount();
  await act(async () => {
    answer(json({ versionId: 'v', versionNumber: 1 }, 201));
    // A macrotask, so that every step of reading the answer has run.
    await new Promise((resolve) => setTimeout(resolve));
  });

  expect(onSaved).not.toHaveBeenCalled();
});
