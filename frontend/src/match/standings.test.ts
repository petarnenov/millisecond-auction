import { expect, test } from 'vitest';
import type { Bot } from './scene';
import { leaders, standings } from './standings';

function bots(...credits: (number | { bankrupt: number })[]): Bot[] {
  return credits.map((each, index) => ({
    seat: index + 1,
    credits: typeof each === 'number' ? each : each.bankrupt,
    bankrupt: typeof each !== 'number',
  }));
}

const seats = (ranked: readonly Bot[]) => ranked.map((bot) => bot.seat);

test('ranks by credits, then by seat', () => {
  expect(seats(standings(bots(5, 9, 5, 12)))).toEqual([4, 2, 1, 3]);
});

test('does not reorder the given bots', () => {
  const given = bots(1, 2);

  standings(given);

  expect(seats(given)).toEqual([1, 2]);
});

test('the bot with the most credits leads alone', () => {
  expect(seats(leaders(bots(5, 9, 8)))).toEqual([2]);
});

test('equal credits share the lead', () => {
  expect(seats(leaders(bots(9, 2, 9)))).toEqual([1, 3]);
});

test('a bankrupt bot does not lead, whatever it holds', () => {
  expect(seats(leaders(bots({ bankrupt: 50 }, 3, 2)))).toEqual([2]);
});

test('nobody leads when every bot is bankrupt', () => {
  expect(leaders(bots({ bankrupt: 0 }, { bankrupt: 0 }))).toEqual([]);
});
