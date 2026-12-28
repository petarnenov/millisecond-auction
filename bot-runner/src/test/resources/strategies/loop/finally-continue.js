export function decide(input) {
  for (;;) {
    try {
      throw 1;
    } finally {
      continue;
    }
  }
}
