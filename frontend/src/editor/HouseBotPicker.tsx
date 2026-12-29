import type { HouseBot } from '../api/strategyApi';
import type { HouseBots } from './useHouseBots';

/** The seat of the first chosen house bot: the player has seat 1. */
const FIRST_HOUSE_SEAT = 2;

interface HouseBotPickerProps {
  readonly bots: HouseBots;
  readonly chosen: readonly HouseBot[];
  readonly onToggle: (versionId: string) => void;
  readonly onReload: () => void;
}

export function HouseBotPicker({
  bots,
  chosen,
  onToggle,
  onReload,
}: HouseBotPickerProps) {
  return (
    <fieldset>
      <legend>House bots</legend>
      {bots === undefined && <p>Loading the house bots.</p>}
      <div role="status">
        {bots === 'failed' && <p>The house bots could not be loaded.</p>}
      </div>
      {bots === 'failed' && (
        <button type="button" onClick={onReload}>
          Load again
        </button>
      )}
      {typeof bots === 'object' &&
        bots.map((bot) => (
          <label key={bot.versionId}>
            <input
              type="checkbox"
              checked={chosen.includes(bot)}
              onChange={() => {
                onToggle(bot.versionId);
              }}
            />
            {bot.name}
            {chosen.includes(bot) &&
              ` (Bot ${String(chosen.indexOf(bot) + FIRST_HOUSE_SEAT)})`}
          </label>
        ))}
    </fieldset>
  );
}
