import { describe, expect, test } from 'vitest';
import { GLYPH_COLUMNS, GLYPH_TONES, glyphBlocks } from './glyph';

async function sha256(text: string): Promise<string> {
  const digest = await crypto.subtle.digest(
    'SHA-256',
    new TextEncoder().encode(text),
  );
  return [...new Uint8Array(digest)]
    .map((byte) => byte.toString(16).padStart(2, '0'))
    .join('');
}

type Blocks = ReturnType<typeof glyphBlocks>;

const cellsOf = (blocks: Blocks) =>
  blocks.map(({ column, row, depth }) => [column, row, depth]);
const outlineOf = (blocks: Blocks) =>
  blocks.map(({ column, row }) => `${String(column)}${String(row)}`).join();
const shapeOf = (hash: string) => JSON.stringify(cellsOf(glyphBlocks(hash)));
const hashOf = (start: string) => start.padEnd(64, '0');

const STRATEGY = 'export function decide() { return { bids: [] }; }';

describe('glyph', () => {
  test.each<[string, number[][]]>([
    ['00000000', [[2, 2, 1]]],
    [
      '40000000',
      [
        [0, 0, 1],
        [4, 0, 1],
        [2, 2, 1],
      ],
    ],
  ])('of a hash starting %s has its fixed cells', (start, cells) => {
    expect(cellsOf(glyphBlocks(hashOf(start)))).toEqual(cells);
  });

  test('fills every cell at the greatest depth for the greatest hash', () => {
    const blocks = glyphBlocks('f'.repeat(64));

    expect(blocks).toHaveLength(25);
    expect(new Set(blocks.map(({ depth }) => depth))).toEqual(new Set([3]));
  });

  test('is mirrored left to right and always has its middle cell', async () => {
    const hashes = await Promise.all(
      Array.from({ length: 50 }, (_, index) => sha256(String(index))),
    );

    for (const blocks of hashes.map(glyphBlocks)) {
      const mirrored = blocks
        .map((block) => ({
          ...block,
          column: GLYPH_COLUMNS - 1 - block.column,
        }))
        .toSorted((a, b) => a.row - b.row || a.column - b.column);

      expect(mirrored).toEqual(blocks);
      expect(blocks).toContainEqual(
        expect.objectContaining({ column: 2, row: 2 }),
      );
    }
  });

  test('is another for one changed character of the code', async () => {
    const changed = STRATEGY.replace('bids', 'bidz');

    expect(shapeOf(await sha256(changed))).not.toBe(
      shapeOf(await sha256(STRATEGY)),
    );
    expect(shapeOf(await sha256(STRATEGY))).toBe(
      shapeOf(await sha256(STRATEGY)),
    );
  });

  test('differs between a thousand codes', async () => {
    const hashes = await Promise.all(
      Array.from({ length: 1000 }, (_, index) =>
        sha256(`${STRATEGY} // ${String(index)}`),
      ),
    );

    expect(new Set(hashes.map(shapeOf)).size).toBe(1000);
  });

  test('shows a difference of depth alone by another tone', async () => {
    const seen = new Map<string, Blocks>();
    let pair: readonly [Blocks, Blocks] | undefined;
    // About one pair in 33,000 has the same outline, so a few hundred codes hold one.
    for (let index = 0; index < 5000 && !pair; index += 1) {
      const blocks = glyphBlocks(await sha256(`code ${String(index)}`));
      const earlier = seen.get(outlineOf(blocks));
      if (
        earlier &&
        JSON.stringify(cellsOf(earlier)) !== JSON.stringify(cellsOf(blocks))
      ) {
        pair = [earlier, blocks];
      }
      seen.set(outlineOf(blocks), blocks);
    }
    if (!pair) throw new Error('no two codes share an outline');

    const [first, second] = pair;
    const tones = (blocks: Blocks) => blocks.map(({ tone }) => tone);
    expect(outlineOf(first)).toBe(outlineOf(second));
    expect(tones(first)).not.toEqual(tones(second));
    expect(new Set(GLYPH_TONES).size).toBe(3);
  });
});
