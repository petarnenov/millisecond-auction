import { Color } from 'three';
import { MAX_BOTS } from '../match/scene';
import type { Rgb } from './model/tint';
import '../bot/bot.css';

const FALLBACK = '#efefef';

/** The seat colours of bot.css, so that there is one palette. */
export function readPalette(): readonly Rgb[] {
  const probe = document.createElement('span');
  document.body.append(probe);
  const colours = Array.from({ length: MAX_BOTS }, (_, index): Rgb => {
    probe.className = `bot-${String(index + 1)}`;
    const css = getComputedStyle(probe).getPropertyValue('--bot').trim();
    const { r, g, b } = new Color(css || FALLBACK);
    return [r, g, b];
  });
  probe.remove();
  return colours;
}
