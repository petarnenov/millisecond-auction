import { describe, expect, test } from 'vitest';
import {
  CORE_LUMINANCE,
  coreColour,
  CROWN_SECONDS,
  crownedWeights,
  luminance,
  type Rgb,
} from './tint';

const SEAT_COLOURS: readonly Rgb[] = [
  [1, 0, 0],
  [0, 1, 0],
  [0, 0, 1],
];
const REST: Rgb = [0.12, 0.22, 0.5];
/** Another bot than the winners has won lately, as in reduced motion. */
const RECENT = [0, 0, 3];
const HALF = CROWN_SECONDS / 2;

test.each<[string, readonly number[] | null, number]>([
  ['while the match has not ended', null, 5],
  ['in a match without a winner', [], 5],
  ['before the last round is over', [1], -0.1],
  ['at the end of the last round', [1], 0],
])('leaves the weights %s', (_, winners, sinceEnd) => {
  expect(crownedWeights(RECENT, winners, sinceEnd)).toEqual(RECENT);
});

describe('after the last round', () => {
  test.each([CROWN_SECONDS, 10])(
    'holds the winner alone from %s s on',
    (sinceEnd) => {
      expect(crownedWeights(RECENT, [1], sinceEnd)).toEqual([1, 0, 0]);
    },
  );

  test('shares a shared win equally', () => {
    expect(crownedWeights(RECENT, [1, 2], CROWN_SECONDS)).toEqual([
      0.5, 0.5, 0,
    ]);
  });

  test('is half way in the middle of the change, however many wins are recent', () => {
    expect(crownedWeights(RECENT, [1], HALF)).toEqual([0.5, 0, 0.5]);
  });

  test('fades a single faint win without raising it first', () => {
    expect(crownedWeights([0, 0, 0.4], [1], HALF)).toEqual([0.5, 0, 0.2]);
  });

  test('starts from no weights at all, as in full motion', () => {
    expect(crownedWeights([0, 0, 0], [2], HALF)).toEqual([0, 0.5, 0]);
  });

  test('keeps the core equally bright and changes it smoothly', () => {
    const colours = Array.from({ length: 241 }, (_, index) =>
      coreColour(
        crownedWeights(RECENT, [1, 2], (index / 240) * CROWN_SECONDS),
        SEAT_COLOURS,
        REST,
      ),
    );

    for (const [index, colour] of colours.entries()) {
      expect(luminance(colour)).toBeCloseTo(CORE_LUMINANCE);
      const before = colours[index - 1] ?? colour;
      colour.forEach((channel, each) => {
        expect(Math.abs(channel - (before[each] ?? 0))).toBeLessThan(0.05);
      });
    }
    expect(colours.at(-1)).not.toEqual(colours[0]);
  });
});
