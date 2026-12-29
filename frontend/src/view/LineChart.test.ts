import { describe, expect, test } from 'vitest';
import { spreadApart } from './LineChart';

const SPAN = { from: 12, to: 204, spacing: 14 };

describe('spreadApart', () => {
  test.each<[string, number[], number[]]>([
    ['nothing', [], []],
    ['one position', [100], [100]],
    ['positions already apart', [20, 100, 180], [20, 100, 180]],
    ['positions exactly the spacing apart', [100, 114], [100, 114]],
    ['equal positions', [100, 100], [100, 114]],
    ['close positions', [100, 105], [100, 114]],
    ['positions above the span', [-5, 0], [12, 26]],
    ['positions below the span', [300, 300], [190, 204]],
    ['one position at each end', [0, 500], [12, 204]],
    ['unsorted positions', [150, 25, 20], [150, 34, 20]],
  ])('places %s', (_, wanted, placed) => {
    expect(spreadApart(wanted, SPAN)).toEqual(placed);
  });

  test.each([SPAN.from, 100, SPAN.to])(
    'keeps eight labels wanted at %i inside the span and the spacing apart',
    (wanted) => {
      const placed = spreadApart(Array<number>(8).fill(wanted), SPAN).toSorted(
        (first, second) => first - second,
      );

      expect(placed).toHaveLength(8);
      expect(placed[0]).toBeGreaterThanOrEqual(SPAN.from);
      expect(placed.at(-1)).toBeLessThanOrEqual(SPAN.to);
      expect(
        placed
          .slice(1)
          .map((position, index) => position - (placed[index] ?? 0)),
      ).toEqual(Array<number>(7).fill(SPAN.spacing));
    },
  );

  test('leaves the wanted positions untouched', () => {
    const wanted = Object.freeze([100, 100]);

    spreadApart(wanted, SPAN);

    expect(wanted).toEqual([100, 100]);
  });
});
