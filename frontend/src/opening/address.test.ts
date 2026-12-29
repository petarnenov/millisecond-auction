import { expect, test } from 'vitest';
import {
  addMatchId,
  EDITOR_ADDRESS,
  LEADERBOARD_ADDRESS,
  matchAddress,
  requestedMatchId,
  requestedPage,
  tournamentAddress,
  type Page,
} from './address';

const address = (search: string) => new URL(search, 'http://localhost/');

const OPENING: Page = { kind: 'opening' };
const EDITOR: Page = { kind: 'editor' };
const LEADERBOARD: Page = { kind: 'leaderboard' };
const MATCH: Page = { kind: 'match', matchId: 'abc' };
const TOURNAMENT: Page = { kind: 'tournament', tournamentId: 't1' };

test.each<[string, Page]>([
  ['', OPENING],
  ['?other=editor', OPENING],
  ['?match=', OPENING],
  ['?tournament=', OPENING],
  ['?editor', EDITOR],
  ['?editor=', EDITOR],
  ['?match=&editor', EDITOR],
  ['?tournament=&editor', EDITOR],
  ['?leaderboard', LEADERBOARD],
  ['?leaderboard=', LEADERBOARD],
  ['?editor&leaderboard', LEADERBOARD],
  ['?tournament=t1', TOURNAMENT],
  ['?editor&leaderboard&tournament=t1', TOURNAMENT],
  ['?match=&tournament=t1', TOURNAMENT],
  ['?match=abc', MATCH],
  ['?editor&match=abc', MATCH],
  ['?editor&leaderboard&tournament=t1&match=abc', MATCH],
])('reads the page of the address "%s"', (search, page) => {
  expect(requestedPage(address(search))).toEqual(page);
});

test.each<[string, string | undefined]>([
  ['', undefined],
  ['?match=', undefined],
  ['?match=abc&editor', 'abc'],
])('reads the match of the address "%s"', (search, matchId) => {
  expect(requestedMatchId(address(search))).toBe(matchId);
});

test('builds the addresses of the editor and the leaderboard', () => {
  expect(EDITOR_ADDRESS).toBe('?editor');
  expect(LEADERBOARD_ADDRESS).toBe('?leaderboard');
});

test('builds the address of a match that is read back', () => {
  expect(matchAddress('abc')).toBe('?match=abc');
  expect(requestedMatchId(address(matchAddress('a b&c=d#e')))).toBe(
    'a b&c=d#e',
  );
});

test('builds the address of a tournament that is read back', () => {
  expect(tournamentAddress('t1')).toBe('?tournament=t1');
  expect(requestedPage(address(tournamentAddress('a b&c=d#e')))).toEqual({
    kind: 'tournament',
    tournamentId: 'a b&c=d#e',
  });
});

test('adds the match to an address and keeps the rest', () => {
  const url = address('?other=1#part');

  addMatchId(url, 'abc');

  expect(url.search).toBe('?other=1&match=abc');
  expect(url.hash).toBe('#part');
});
