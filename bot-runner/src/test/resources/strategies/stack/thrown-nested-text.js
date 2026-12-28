export function decide(input) {
  try {
    throw new Error('nested that deep');
  } catch {}
  return { bids: [] };
}
