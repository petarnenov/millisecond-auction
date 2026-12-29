import { expect, test } from 'vitest';
import { SAMPLE_STRATEGY } from './sampleStrategy';
import { openingDraft, STARTER_STRATEGY } from './starterStrategy';

const saved = { name: 'Mine', code: SAMPLE_STRATEGY, versionId: 'v1' };

test('starts a new draft without a name from the starter strategy', () => {
  expect(openingDraft(undefined)).toEqual({ name: '', code: STARTER_STRATEGY });
});

test('replaces an untouched sample and keeps the name', () => {
  expect(openingDraft({ name: 'Mine', code: SAMPLE_STRATEGY })).toEqual({
    name: 'Mine',
    code: STARTER_STRATEGY,
  });
});

test.each([
  ['an edited sample', { name: '', code: `${SAMPLE_STRATEGY}// mine` }],
  ['a saved sample', { name: 'Mine', code: SAMPLE_STRATEGY, saved }],
])('keeps %s as it is', (_, draft) => {
  expect(openingDraft(draft)).toBe(draft);
});
