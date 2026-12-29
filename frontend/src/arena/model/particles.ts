import { heatOf, smoothstep, type Effect } from './effects';
import {
  APPROACH_RADIUS,
  botAngle,
  CORE_RADIUS,
  ORBIT_RADIUS,
  orbitPoint,
  type Orbiting,
} from './layout';
import type { Rgb } from './tint';

export const PARTICLE_CAPACITY = 6000;
export const TRAIL_PARTICLES = 10;
export const SHATTER_PARTICLES = 16;
export const DOCK_PARTICLES = 8;
export const SPARK_PARTICLES = 12;
export const IMPLOSION_PARTICLES = 40;
export const REDUCED_BRIGHTNESS = 0.5;

const BOT_HEIGHT = 0.1;
const SPARK_COLOUR: Rgb = [1, 0.55, 0.15];

export interface ParticleBuffers {
  readonly positions: Float32Array;
  readonly tints: Float32Array;
  readonly sizes: Float32Array;
}

export interface ParticleScene extends Orbiting {
  /** The part of the trails, bursts and sparks that the quality level draws. */
  readonly share: number;
  /** By seat, the first seat first. */
  readonly colours: readonly Rgb[];
}

interface Point {
  readonly x: number;
  readonly y: number;
  readonly z: number;
}

interface Look {
  readonly colour: Rgb;
  readonly brightness: number;
  readonly size: number;
}

export function createParticleBuffers(
  capacity: number = PARTICLE_CAPACITY,
): ParticleBuffers {
  return {
    positions: new Float32Array(capacity * 3),
    tints: new Float32Array(capacity * 3),
    sizes: new Float32Array(capacity),
  };
}

/** A fixed value from 0 up to 1 for three whole numbers. */
export function noise(first: number, second: number, third: number): number {
  let hash = Math.imul(first ^ 0x9e3779b9, 0x85ebca6b);
  hash = Math.imul(hash ^ second ^ (hash >>> 13), 0xc2b2ae35);
  hash = Math.imul(hash ^ third ^ (hash >>> 16), 0x27d4eb2f);
  return ((hash ^ (hash >>> 15)) >>> 0) / 0x100000000;
}

/** A fixed direction for a particle. */
function scatter(round: number, group: number, index: number): Point {
  const turn = 2 * Math.PI * noise(round, group, index * 2);
  const y = 2 * noise(round, group, index * 2 + 1) - 1;
  const flat = Math.sqrt(1 - y * y);
  return { x: Math.cos(turn) * flat, y, z: Math.sin(turn) * flat };
}

function along(from: Point, way: Point, far: number): Point {
  return {
    x: from.x + way.x * far,
    y: from.y + way.y * far,
    z: from.z + way.z * far,
  };
}

class ParticleWriter {
  count = 0;

  constructor(private readonly buffers: ParticleBuffers) {}

  add(point: Point, { colour, brightness, size }: Look): void {
    const { positions, tints, sizes } = this.buffers;
    if (this.count >= sizes.length) return;
    const at = this.count * 3;
    positions[at] = point.x;
    positions[at + 1] = point.y;
    positions[at + 2] = point.z;
    tints[at] = colour[0] * brightness;
    tints[at + 1] = colour[1] * brightness;
    tints[at + 2] = colour[2] * brightness;
    sizes[this.count] = size;
    this.count += 1;
  }
}

interface Drawing {
  readonly writer: ParticleWriter;
  readonly scene: ParticleScene;
}

type Painter = (drawing: Drawing, effect: Effect) => void;

const PAINTERS: Readonly<Partial<Record<Effect['kind'], Painter>>> = {
  comet: drawComet,
  dock: drawDock,
  shatter: drawShatter,
  settle: drawSettle,
  fade: drawFade,
  implosion: drawImplosion,
};

/** Writes the particles of the active effects and returns how many there are. */
export function writeParticles(
  effects: readonly Effect[],
  scene: ParticleScene,
  buffers: ParticleBuffers,
): number {
  const drawing = { writer: new ParticleWriter(buffers), scene };
  for (const effect of effects) PAINTERS[effect.kind]?.(drawing, effect);
  drawSparks(drawing, effects);
  return drawing.writer.count;
}

function colourOf({ scene }: Drawing, { seat }: Effect): Rgb {
  return scene.colours[seat - 1] ?? [1, 1, 1];
}

function shareOf({ scene }: Drawing, particles: number): number {
  return Math.round(particles * scene.share);
}

function brightnessOf({ strength }: Effect): number {
  return 0.25 + 1.25 * strength;
}

function headSize({ strength }: Effect): number {
  return 0.2 + 0.2 * strength;
}

/** A point on the way of a bid from its bot towards the core; 1 is where the comet ends. */
function pathPoint(
  { scene }: Drawing,
  effect: Effect,
  progress: number,
): Point {
  const angle = botAngle(effect.seat, scene);
  const from = orbitPoint(angle, ORBIT_RADIUS);
  const to = orbitPoint(angle, APPROACH_RADIUS);
  const bid = effect.bid ?? 0;
  const spread = (noise(effect.round, bid, 0) - 0.5) * 0.7;
  const arc = Math.sin(Math.PI * progress) * noise(effect.round, bid, 1) * 0.8;
  const side = Math.sin(Math.PI * Math.min(1, progress * 0.75)) * spread;
  return {
    x: from.x + (to.x - from.x) * progress + Math.cos(angle) * side,
    y: BOT_HEIGHT + arc,
    z: from.z + (to.z - from.z) * progress - Math.sin(angle) * side,
  };
}

function drawComet(drawing: Drawing, effect: Effect): void {
  const reduced = drawing.scene.motion === 'reduced';
  const rise = smoothstep(effect.progress * 2.5);
  const head = {
    colour: colourOf(drawing, effect),
    brightness:
      brightnessOf(effect) * rise * (reduced ? REDUCED_BRIGHTNESS : 1),
    size: headSize(effect),
  };
  drawing.writer.add(pathPoint(drawing, effect, effect.progress), head);
  if (!reduced) drawTrail(drawing, effect, head);
}

function drawTrail(drawing: Drawing, effect: Effect, head: Look): void {
  const trail = shareOf(drawing, TRAIL_PARTICLES);
  for (let index = 1; index <= trail; index += 1) {
    const behind = effect.progress - (index * 0.4) / trail;
    if (behind <= 0) break;
    const fade = 1 - index / (trail + 1);
    drawing.writer.add(pathPoint(drawing, effect, behind), {
      colour: head.colour,
      brightness: head.brightness * fade * 0.6,
      size: 0.18 * fade,
    });
  }
}

/** The bid on its last way from the end of the comet into the core. */
function inwardPoint(drawing: Drawing, effect: Effect): Point {
  const end = pathPoint(drawing, effect, 1);
  const length = Math.hypot(end.x, end.z);
  const radius = length - (length - CORE_RADIUS) * smoothstep(effect.progress);
  const scale = radius / length;
  return { x: end.x * scale, y: end.y * scale, z: end.z * scale };
}

function drawDock(drawing: Drawing, effect: Effect): void {
  const look = {
    colour: colourOf(drawing, effect),
    brightness: brightnessOf(effect) * (1 - effect.progress),
    size: 0.14,
  };
  const head = inwardPoint(drawing, effect);
  drawing.writer.add(head, { ...look, size: 0.45 });
  for (let index = 0; index < shareOf(drawing, DOCK_PARTICLES); index += 1) {
    const way = scatter(effect.round, effect.bid ?? 0, index);
    drawing.writer.add(along(head, way, 0.6 * effect.progress), look);
  }
}

function drawShatter(drawing: Drawing, effect: Effect): void {
  const look = {
    colour: colourOf(drawing, effect),
    brightness: brightnessOf(effect) * (1 - effect.progress),
    size: 0.13,
  };
  const centre = pathPoint(drawing, effect, 1);
  const far = 0.9 * (1 - (1 - effect.progress) ** 2);
  for (let index = 0; index < shareOf(drawing, SHATTER_PARTICLES); index += 1) {
    const way = scatter(effect.round, effect.bid ?? 0, index);
    drawing.writer.add(along(centre, way, far), look);
  }
}

function drawSettle(drawing: Drawing, effect: Effect): void {
  drawing.writer.add(inwardPoint(drawing, effect), dimmed(drawing, effect));
}

function drawFade(drawing: Drawing, effect: Effect): void {
  drawing.writer.add(pathPoint(drawing, effect, 1), dimmed(drawing, effect));
}

function dimmed(drawing: Drawing, effect: Effect): Look {
  return {
    colour: colourOf(drawing, effect),
    brightness:
      brightnessOf(effect) * REDUCED_BRIGHTNESS * (1 - effect.progress),
    size: headSize(effect),
  };
}

function botPoint({ scene }: Drawing, seat: number): Point {
  const { x, z } = orbitPoint(botAngle(seat, scene), ORBIT_RADIUS);
  return { x, y: BOT_HEIGHT, z };
}

function drawImplosion(drawing: Drawing, effect: Effect): void {
  if (drawing.scene.motion === 'reduced') return;
  const centre = botPoint(drawing, effect.seat);
  const look = {
    colour: colourOf(drawing, effect),
    brightness: 1.5 * Math.sin(Math.PI * effect.progress),
    size: 0.16,
  };
  const far = 1.6 * (1 - smoothstep(effect.progress));
  const particles = shareOf(drawing, IMPLOSION_PARTICLES);
  for (let index = 0; index < particles; index += 1) {
    const way = scatter(effect.round, effect.seat, index);
    drawing.writer.add(along(centre, way, far), look);
  }
}

function drawSparks(drawing: Drawing, effects: readonly Effect[]): void {
  if (drawing.scene.motion === 'reduced') return;
  for (let seat = 1; seat <= drawing.scene.botCount; seat += 1) {
    const heat = heatOf(effects, seat);
    if (heat > 0) drawSparksOf(drawing, seat, heat);
  }
}

function drawSparksOf(drawing: Drawing, seat: number, heat: number): void {
  const centre = botPoint(drawing, seat);
  for (let index = 0; index < shareOf(drawing, SPARK_PARTICLES); index += 1) {
    const age = (drawing.scene.time * 1.5 + noise(seat, index, 2)) % 1;
    const way = scatter(seat, seat, index);
    const upward = { x: way.x * 0.7, y: Math.abs(way.y) * 1.4, z: way.z * 0.7 };
    drawing.writer.add(along(centre, upward, age), {
      colour: SPARK_COLOUR,
      brightness: 2 * heat * Math.sin(Math.PI * age),
      size: 0.11,
    });
  }
}
