export type Motion = 'full' | 'reduced';

export const CORE_RADIUS = 1;
/** Where a comet ends: a winner docks from here, a loser breaks up here. */
export const APPROACH_RADIUS = 1.7;
export const ORBIT_RADIUS = 4;
/** How high above the plane of the orbit the glyphs float. */
export const GLYPH_HEIGHT = 0.1;
export const ORBIT_SECONDS = 60;
export const CAMERA_FOV = 40;
export const CAMERA_ELEVATION = Math.PI / 4;

// The share of each half of the picture that the orbit may fill; the rest is left for labels.
const FILLED_WIDTH = 0.8;
const FILLED_HEIGHT = 0.72;

export interface Orbiting {
  readonly botCount: number;
  readonly time: number;
  readonly motion: Motion;
}

export interface GroundPoint {
  readonly x: number;
  readonly z: number;
}

export function botAngle(
  seat: number,
  { botCount, time, motion }: Orbiting,
): number {
  const start = Math.PI + (2 * Math.PI * (seat - 1)) / botCount;
  return motion === 'reduced'
    ? start
    : start + (2 * Math.PI * time) / ORBIT_SECONDS;
}

export function orbitPoint(angle: number, radius: number): GroundPoint {
  return { x: Math.sin(angle) * radius, z: Math.cos(angle) * radius };
}

/** Where the camera stands, looking at the core, so that the whole orbit fits the panel. */
export function cameraPlacement(aspect: number): { y: number; z: number } {
  const tanHalf = Math.tan((CAMERA_FOV * Math.PI) / 360);
  const rise = Math.sin(CAMERA_ELEVATION);
  const reach = Math.cos(CAMERA_ELEVATION);
  const distance =
    ORBIT_RADIUS *
    Math.max(
      Math.hypot(reach, 1 / (FILLED_WIDTH * tanHalf * aspect)),
      reach + rise / (FILLED_HEIGHT * tanHalf),
    );
  return { y: distance * rise, z: distance * reach };
}
