function* naturals() {
  for (let i = 0; ; i++) yield i;
}

export function decide(input) {
  let sum = 0;
  for (const value of naturals()) sum += value;
}
