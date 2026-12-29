import type { Problem, ValidationReply } from '../api/strategyApi';

export function validationText(reply: ValidationReply): string {
  switch (reply.kind) {
    case 'ok':
      return reply.value.valid
        ? `The strategy is valid. It played ${String(reply.value.rounds)} rounds without a problem.`
        : problemText(reply.value.problem);
    case 'invalid':
      return 'The code cannot be checked. It contains characters that are not allowed.';
    case 'unavailable':
      return 'The strategy could not be checked. Try again.';
  }
}

function problemText({ code, round }: Problem): string {
  const inRound = `Round ${String(round)}: `;
  switch (code) {
    case 'SYNTAX_ERROR':
      return 'The code is not valid JavaScript. If a place in the editor is underlined, start there.';
    case 'MISSING_DECIDE':
      return 'The code has no exported function named decide.';
    case 'INVALID_OUTPUT':
      return `${inRound}decide returned something that is not a valid answer. Return { bids: [{ jobId, price }], memory } with jobs from the input and whole prices whose total you can pay.`;
    case 'EXCEPTION':
      return `${inRound}the code threw an error.`;
    case 'LIMIT_EXCEEDED':
      return `${inRound}the strategy went over a limit: too many statements, too much memory, too many nested calls, or a source or answer that is too long.`;
  }
}
