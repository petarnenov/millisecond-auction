import { cleanup, render, screen } from '@testing-library/react';
import { act } from 'react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { App } from './App';
import type { Opening } from './opening/openMatch';

const requests: string[] = [];

beforeEach(() => {
  vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', true);
  vi.stubGlobal('fetch', (url: string) => {
    requests.push(url);
    return new Promise<Response>(() => undefined);
  });
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  requests.length = 0;
});

async function show(opening: Promise<Opening>) {
  const view = render(<App kind="match" opening={opening} />);
  await act(() => Promise.resolve());
  return view;
}

test('shows the application name while the match is opened', async () => {
  await show(new Promise<Opening>(() => undefined));

  expect(
    screen.getByRole('heading', { name: 'Millisecond Auction' }),
  ).toBeDefined();
  expect(screen.getByText('Opening a match.')).toBeDefined();
  expect(requests).toEqual([]);
});

test('links from the match page to the editor', async () => {
  await show(new Promise<Opening>(() => undefined));

  const link = screen.getByRole('link', { name: 'Write a strategy' });
  expect(link.getAttribute('href')).toBe('?editor');
});

test('follows the opened match', async () => {
  await show(Promise.resolve({ kind: 'opened', matchId: 'abc' }));

  expect(screen.getByRole('region', { name: 'Summary' })).toBeDefined();
  expect(requests).toEqual(['/api/matches/abc']);
});

test('shows a fixed text when no match could be opened', async () => {
  await show(Promise.resolve({ kind: 'failed' }));

  expect(
    screen.getByText(
      'A match could not be opened. Reload the page to try again.',
    ),
  ).toBeDefined();
});

test('shows the tournament page without opening a match', () => {
  render(<App kind="tournament" tournamentId="t1" />);

  expect(screen.getByRole('heading', { name: 'Tournament' })).toBeDefined();
  expect(screen.getByRole('link', { name: 'Leaderboard' })).toBeDefined();
  expect(requests).toContain('/api/tournaments/t1');
  expect(requests).not.toContain('/api/matches');
});

test('shows the leaderboard page without a link to itself', () => {
  render(<App kind="leaderboard" />);

  expect(screen.getByRole('heading', { name: 'Leaderboard' })).toBeDefined();
  expect(screen.queryByRole('link', { name: 'Leaderboard' })).toBeNull();
  expect(screen.getByRole('link', { name: 'Write a strategy' })).toBeDefined();
  expect(requests).toEqual(['/api/leaderboard']);
});

test('ignores an opening that settles after unmount', async () => {
  let resolve: (opening: Opening) => void = () => undefined;
  const promise = new Promise<Opening>((settle) => {
    resolve = settle;
  });
  const view = await show(promise);

  view.unmount();
  await act(async () => {
    resolve({ kind: 'opened', matchId: 'abc' });
    await promise;
  });

  expect(requests).toEqual([]);
});
