/** What an operation answered: its value, an outcome that it names, or no usable answer. */
export type Reply<T, Outcome extends string = never> =
  | { readonly kind: 'ok'; readonly value: T }
  | { readonly kind: Outcome }
  | { readonly kind: 'unavailable' };

export interface Expected<T, Outcome extends string> {
  /** Gives nothing for a body of another shape. */
  readonly read: (response: Response) => Promise<T | undefined>;
  readonly outcomes?: ReadonlyMap<number, Outcome>;
}

/** The body of an error answer is never read: its text is not meant for the page. */
export async function request<T, Outcome extends string = never>(
  url: string,
  init: RequestInit,
  { read, outcomes }: Expected<T, Outcome>,
): Promise<Reply<T, Outcome>> {
  try {
    const response = await fetch(url, init);
    const outcome = outcomes?.get(response.status);
    if (outcome !== undefined) return { kind: outcome };
    const value = response.ok ? await read(response) : undefined;
    return value === undefined
      ? { kind: 'unavailable' }
      : { kind: 'ok', value };
  } catch {
    // A failed connection, an abort and a broken body all mean no answer.
    return { kind: 'unavailable' };
  }
}

export function jsonPost(body: unknown): RequestInit {
  return {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  };
}

export function hasText<K extends string>(
  value: unknown,
  key: K,
): value is Record<K, string> {
  return typeof field(value, key) === 'string';
}

export function isWholeNumber(value: unknown): value is number {
  return Number.isSafeInteger(value);
}

/** Gives nothing unless the body is a list of which every element can be read. */
export function listOf<T>(
  body: unknown,
  read: (element: unknown) => T | undefined,
): T[] | undefined {
  if (!Array.isArray(body)) return undefined;
  const elements: T[] = [];
  for (const element of body as unknown[]) {
    const value = read(element);
    if (value === undefined) return undefined;
    elements.push(value);
  }
  return elements;
}

export function field(value: unknown, key: string): unknown {
  return typeof value === 'object' && value !== null
    ? (value as Readonly<Record<string, unknown>>)[key]
    : undefined;
}
