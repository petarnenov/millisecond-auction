import { expect, test } from 'vitest';
import apiSample from '../../../api/src/main/resources/strategies/sample.js?raw';
import { SAMPLE_STRATEGY } from './sampleStrategy';

test('is the sample of the API byte for byte', () => {
  expect(SAMPLE_STRATEGY).toBe(apiSample);
});
