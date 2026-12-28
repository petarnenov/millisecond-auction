export function decide(input) {
  let sum = 0;
  for (let i = 0; i < 10; i++) sum += i;
  throw new Error('failed on purpose');
}
