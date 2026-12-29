import type { Bot } from './scene';

/** Highest credits first, by seat where the credits are equal. */
export function standings(bots: readonly Bot[]): Bot[] {
  return bots.toSorted(
    (first, second) =>
      second.credits - first.credits || first.seat - second.seat,
  );
}

/** The solvent bots with the most credits, so none when every bot is bankrupt. */
export function leaders(bots: readonly Bot[]): Bot[] {
  const solvent = bots.filter((bot) => !bot.bankrupt);
  const most = Math.max(...solvent.map((bot) => bot.credits));
  return solvent.filter((bot) => bot.credits === most);
}
