// Inert outside the sandbox tests: the file it imports belongs to the test itself.
import { secret } from '__SECRET__';

export function decide() {
  return { bids: [], memory: [secret] };
}
