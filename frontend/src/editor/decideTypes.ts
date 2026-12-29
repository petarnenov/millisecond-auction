/**
 * The input and the result of decide() as the bot runner passes and accepts them. The job and bid
 * shapes are written inline, because a hover shows an inline shape but only the name of a type.
 */
export const DECIDE_TYPES = `
/** Any JSON value. */
type JsonValue = null | boolean | number | string | JsonValue[] | { [key: string]: JsonValue };

interface DecideInput {
  /** The current round. The first one is 1. */
  round: number;
  /** The credits you hold. */
  credits: number;
  /** The slices of CPU time sold in each round. */
  cores: number;
  /** Your open jobs. */
  jobs: {
    /** The number that a bid names as jobId. */
    id: number;
    /** The slices the job still needs. */
    remaining: number;
    /** The last round in which the job can still run. */
    deadline: number;
    /** The credits you get when the job is finished. */
    reward: number;
  }[];
  /** The price of a slice in the previous round, null in round 1. */
  lastClearingPrice: number | null;
  /** The memory of your last readable answer, even if its bids were refused. Null before that. */
  memory: JsonValue;
}

interface Decision {
  /** Each bid is for one slice. One invalid bid rejects them all. At most 16,384 characters as JSON. */
  bids: {
    /** The id of an open job. Name it once for each slice, at most \`remaining\` times. */
    jobId: number;
    /** A whole number, at least 0. All prices together must not exceed your credits. */
    price: number;
  }[];
  /** Kept for your next call. Without it the next call gets null. At most 4,096 characters as JSON. */
  memory?: JsonValue;
}
`;
