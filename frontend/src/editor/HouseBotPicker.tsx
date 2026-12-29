import type { HouseBot } from '../api/strategyApi';
import type { HouseBots } from './useHouseBots';

interface HouseBotPickerProps {
  readonly bots: HouseBots;
  readonly chosen: readonly HouseBot[];
  /** Gets the position of a bot among the chosen ones, from 0. */
  readonly seatLabel: ((position: number) => string) | undefined;
  readonly onToggle: (versionId: string) => void;
  readonly onReload: () => void;
}

export function HouseBotPicker({
  bots,
  chosen,
  seatLabel,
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
            {seatLabel &&
              chosen.includes(bot) &&
              ` (${seatLabel(chosen.indexOf(bot))})`}
          </label>
        ))}
    </fieldset>
  );
}
