import { cleanup, render, screen, within } from '@testing-library/react';
import { afterEach, expect, test } from 'vitest';
import type { Page } from './opening/address';
import { PageLinks } from './PageLinks';

const EDITOR = ['Write a strategy', '?editor'];
const LEADERBOARD = ['Leaderboard', '?leaderboard'];

afterEach(cleanup);

test.each<[Page['kind'], string[][]]>([
  ['opening', [EDITOR, LEADERBOARD]],
  ['match', [EDITOR, LEADERBOARD]],
  ['tournament', [EDITOR, LEADERBOARD]],
  ['leaderboard', [EDITOR]],
  ['editor', [LEADERBOARD]],
])('links from the %s page to the other pages', (current, links) => {
  render(<PageLinks current={current} />);

  const nav = screen.getByRole('navigation', { name: 'Pages' });
  expect(
    within(nav)
      .getAllByRole('link')
      .map((link) => [link.textContent, link.getAttribute('href')]),
  ).toEqual(links);
});
