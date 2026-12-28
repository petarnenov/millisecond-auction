function recurse() {
  try {
    recurse();
  } catch {}
}

export function decide(input) {
  recurse();
  return { bids: [] };
}
