export const GLYPH_ROWS = 5;
export const GLYPH_COLUMNS = 5;
/** The brightness of the seat colour for the depths 1 to 3, so that depth shows from the front. */
export const GLYPH_TONES = [0.3, 0.6, 1.1] as const;

// The left three columns are free; the other two mirror the first two.
const FREE_COLUMNS = 3;
const HASH_BITS = FREE_COLUMNS * GLYPH_ROWS * 2;

export interface GlyphBlock {
  readonly column: number;
  readonly row: number;
  /** From 1 to 3. */
  readonly depth: number;
  readonly tone: number;
}

/** The filled cells of the glyph of a code hash, at least the one in the middle. */
export function glyphBlocks(codeHash: string): readonly GlyphBlock[] {
  const bits = Number.parseInt(codeHash.slice(0, 8), 16) >>> (32 - HASH_BITS);

  return Array.from({ length: GLYPH_ROWS * GLYPH_COLUMNS }, (_, cell) => {
    const column = cell % GLYPH_COLUMNS;
    const row = Math.floor(cell / GLYPH_COLUMNS);
    return { column, row, depth: depthAt(bits, column, row) };
  })
    .filter(({ depth }) => depth > 0)
    .map((block) => ({ ...block, tone: GLYPH_TONES[block.depth - 1] ?? 1 }));
}

function depthAt(bits: number, column: number, row: number): number {
  const free = Math.min(column, GLYPH_COLUMNS - 1 - column);
  const index = row * FREE_COLUMNS + free;
  const depth = (bits >>> (HASH_BITS - 2 - 2 * index)) & 3;
  const middle =
    column === (GLYPH_COLUMNS - 1) / 2 && row === (GLYPH_ROWS - 1) / 2;
  return middle && depth === 0 ? 1 : depth;
}
