import { describe, expect, test } from 'vitest';
import type { Effect, EffectKind } from './effects';
import type { Motion } from './layout';
import {
  createParticleBuffers,
  PARTICLE_CAPACITY,
  writeParticles,
} from './particles';
import { QUALITY_SETTINGS } from './quality';

const SEATS = 4;
const LOWEST_SHARE = QUALITY_SETTINGS.low.particleShare;

const effect = (kind: EffectKind, bid = 0): Effect => ({
  kind,
  round: 1,
  seat: (bid % SEATS) + 1,
  progress: 0.5,
  strength: 1,
  bid,
});

interface Drawn {
  readonly share?: number;
  readonly motion?: Motion;
  readonly capacity?: number;
}

/** The particles written for some effects: how many, and the place of each. */
function draw(effects: readonly Effect[], drawn: Drawn = {}) {
  const { share = 1, motion = 'full', capacity } = drawn;
  const buffers = createParticleBuffers(capacity);
  const scene = { botCount: SEATS, time: 0.2, motion, share, colours: [] };
  const count = writeParticles(effects, scene, buffers);
  const places = Array.from({ length: count }, (_, index) =>
    buffers.positions.subarray(index * 3, index * 3 + 3).join(),
  );
  return { count, places };
}

describe('particles', () => {
  test.each<[string, EffectKind]>([
    ['the trail of a comet', 'comet'],
    ['the burst of a won bid', 'dock'],
    ['the burst of a lost bid', 'shatter'],
    ['the sparks of a fee', 'heat'],
    ['an implosion', 'implosion'],
  ])('are fewer for %s at a smaller share', (_, kind) => {
    const counts = [1, 0.5, LOWEST_SHARE].map(
      (share) => draw([effect(kind)], { share }).count,
    );

    expect(counts).toEqual([...new Set(counts)].toSorted((a, b) => b - a));
  });

  test.each<EffectKind>(['comet', 'dock'])(
    'keep the head of every %s at the lowest share',
    (kind) => {
      const effects = Array.from({ length: 40 }, (_, bid) => effect(kind, bid));
      // The head of a bid is the first particle written for it.
      const heads = effects.map((each) => draw([each]).places[0]);

      const { places } = draw(effects, { share: LOWEST_SHARE });

      expect(places).toEqual(expect.arrayContaining(heads));
    },
  );

  test('have no sparks, trail or implosion with reduced motion', () => {
    const motion = 'reduced';

    expect(draw([effect('heat')], { motion }).count).toBe(0);
    expect(draw([effect('implosion')], { motion }).count).toBe(0);
    expect(draw([effect('comet')], { motion }).count).toBe(1);
  });

  test.each([5, undefined])(
    'are never more than the buffers hold, capacity %s',
    (capacity) => {
      const effects = Array.from({ length: 1000 }, (_, bid) =>
        effect('comet', bid),
      );

      expect(draw(effects, { capacity }).count).toBe(
        capacity ?? PARTICLE_CAPACITY,
      );
    },
  );
});
