import { expect, test } from 'vitest';
import {
  addMatchId,
  asksForEditor,
  EDITOR_ADDRESS,
  matchAddress,
  requestedMatchId,
} from './address';

const address = (search: string) => new URL(search, 'http://localhost/');

test.each<[string, string | undefined, boolean]>([
  ['', undefined, false],
  ['?editor', undefined, true],
  ['?editor=', undefined, true],
  ['?match=', undefined, false],
  ['?match=abc', 'abc', false],
  ['?match=abc&editor', 'abc', false],
  ['?editor&match=abc', 'abc', false],
  ['?match=&editor', undefined, true],
  ['?other=editor', undefined, false],
])('reads the address "%s"', (search, matchId, editor) => {
  expect(requestedMatchId(address(search))).toBe(matchId);
  expect(asksForEditor(address(search))).toBe(editor);
});

test('builds the address of the editor', () => {
  expect(EDITOR_ADDRESS).toBe('?editor');
});

test('builds the address of a match that is read back', () => {
  expect(matchAddress('abc')).toBe('?match=abc');
  expect(requestedMatchId(address(matchAddress('a b&c=d#e')))).toBe(
    'a b&c=d#e',
  );
});

test('adds the match to an address and keeps the rest', () => {
  const url = address('?other=1#part');

  addMatchId(url, 'abc');

  expect(url.search).toBe('?other=1&match=abc');
  expect(url.hash).toBe('#part');
});
