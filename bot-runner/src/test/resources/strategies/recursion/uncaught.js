function recurse() {
  return 1 + recurse();
}

export function decide(input) {
  return recurse();
}
