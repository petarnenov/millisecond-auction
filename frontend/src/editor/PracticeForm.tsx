import { startMatch } from '../api/matchApi';
import { StartForm, type Contest, type StartProps } from './StartForm';

/** The seat of the first chosen house bot: the player has seat 1. */
const FIRST_HOUSE_SEAT = 2;

const PRACTICE_MATCH: Contest = {
  name: 'Practice match',
  intro: 'Your strategy plays as Bot 1. Practice matches have no thinking fee.',
  button: 'Start practice match',
  start: startMatch,
  unsavedText: 'Save the strategy with this name and code to start a match.',
  failureTexts: {
    invalid: 'The match was not started. Check the seed and the chosen bots.',
    notFound: 'A chosen strategy no longer exists. Save the strategy again.',
    unavailable: 'It is not known whether the match was started. Try again.',
  },
  seatLabel: (position) => `Bot ${String(position + FIRST_HOUSE_SEAT)}`,
};

export function PracticeForm(props: StartProps) {
  return <StartForm contest={PRACTICE_MATCH} {...props} />;
}
