import { afterEach, expect, test, vi } from 'vitest';
import { readDraft, writeDraft } from './strategyDraft';

const KEY = 'strategyDraft';
const SAVED = { name: 'Mine', code: 'code', versionId: 'v' };

afterEach(() => {
  vi.restoreAllMocks();
  window.sessionStorage.clear();
});

const refused = () => {
  throw new DOMException('refused', 'SecurityError');
};

test('has no draft before one is written', () => {
  expect(readDraft()).toBeUndefined();
});

test.each([
  { name: '', code: '' },
  { name: 'Mine', code: 'code' },
  { name: 'Mine', code: 'changed', saved: SAVED },
])('reads back the written draft %j', (draft) => {
  writeDraft(draft);

  expect(readDraft()).toEqual(draft);
});

test.each([
  '{',
  'null',
  '"text"',
  '[]',
  '{}',
  '{"name":"Mine"}',
  '{"code":"code"}',
  '{"name":1,"code":"code"}',
  '{"name":"Mine","code":null}',
])('has no draft for the stored content %s', (content) => {
  window.sessionStorage.setItem(KEY, content);

  expect(readDraft()).toBeUndefined();
});

test.each([
  null,
  'v',
  {},
  { code: 'code', versionId: 'v' },
  { name: 'Mine', versionId: 'v' },
  { name: 'Mine', code: 'code' },
  { name: 'Mine', code: 'code', versionId: 1 },
])('keeps the text and drops the broken saved part %j', (saved) => {
  window.sessionStorage.setItem(
    KEY,
    JSON.stringify({ name: 'Mine', code: 'code', saved }),
  );

  expect(readDraft()).toStrictEqual({
    name: 'Mine',
    code: 'code',
    saved: undefined,
  });
});

test('has no draft when the storage refuses to read', () => {
  writeDraft({ name: 'Mine', code: 'code' });
  const read = vi
    .spyOn(Storage.prototype, 'getItem')
    .mockImplementation(refused);

  expect(readDraft()).toBeUndefined();
  expect(read).toHaveBeenCalled();
});

test('goes on when the storage refuses to write', () => {
  const written = vi
    .spyOn(Storage.prototype, 'setItem')
    .mockImplementation(refused);

  expect(() => {
    writeDraft({ name: 'Mine', code: 'code' });
  }).not.toThrow();
  expect(written).toHaveBeenCalled();
});
