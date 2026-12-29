import { startTournament } from '../api/tournamentApi';
import { StartForm, type Contest, type StartProps } from './StartForm';

const TOURNAMENT: Contest = {
  name: 'Tournament',
  intro:
    'Your strategy and the chosen house bots enter a tournament, in which every pair plays one match. Tournament matches have no thinking fee.',
  button: 'Submit to a tournament',
  start: startTournament,
  unsavedText: 'Save the strategy with this name and code to submit it.',
  failureTexts: {
    invalid:
      'The tournament was not started. Check the seed and the chosen bots.',
    notFound: 'An entered strategy no longer exists. Save the strategy again.',
    unavailable:
      'It is not known whether the tournament was started. Try again.',
  },
};

export function TournamentForm(props: StartProps) {
  return <StartForm contest={TOURNAMENT} {...props} />;
}
