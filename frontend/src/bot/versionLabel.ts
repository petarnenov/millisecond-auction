export function versionLabel({
  name,
  versionNumber,
}: {
  readonly name: string;
  readonly versionNumber: number;
}): string {
  return `${name}, version ${String(versionNumber)}`;
}
