import type { Bot } from '../match/scene';
import { standings } from '../match/standings';
import { BotLabel } from '../bot/BotMark';

export function StandingsTable({ bots }: { readonly bots: readonly Bot[] }) {
  return (
    <table className="standings">
      <caption>Standings</caption>
      <thead>
        <tr>
          <th scope="col">Bot</th>
          <th scope="col">Credits</th>
          <th scope="col">State</th>
        </tr>
      </thead>
      <tbody>
        {standings(bots).map((bot) => (
          <tr key={bot.seat}>
            <th scope="row">
              <BotLabel seat={bot.seat} />
            </th>
            <td>{bot.credits}</td>
            <td>{bot.bankrupt ? 'Bankrupt' : 'In play'}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}
