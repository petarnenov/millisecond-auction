import { init } from '@arguslog/sdk-react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';

vi.mock('@arguslog/sdk-react', () => ({ init: vi.fn() }));

const DSN = 'arguslog://key@localhost:1/api/1';

beforeEach(() => {
  vi.resetModules();
  vi.mocked(init).mockClear();
});

afterEach(() => {
  vi.unstubAllEnvs();
});

test('stays off without a DSN', async () => {
  const { installArguslog } = await import('./arguslog');

  installArguslog();

  expect(init).not.toHaveBeenCalled();
});

test('starts with the DSN and release of the build', async () => {
  vi.stubEnv('VITE_ARGUSLOG_DSN', DSN);
  vi.stubEnv('VITE_APP_RELEASE', '1.2.3');
  const { installArguslog } = await import('./arguslog');

  installArguslog();

  expect(init).toHaveBeenCalledWith({
    dsn: DSN,
    environment: 'test',
    release: '1.2.3',
    integrations: ['globalHandlers', 'autoBreadcrumbs'],
  });
});

test('starts only once', async () => {
  vi.stubEnv('VITE_ARGUSLOG_DSN', DSN);
  const { installArguslog } = await import('./arguslog');

  installArguslog();
  installArguslog();

  expect(init).toHaveBeenCalledTimes(1);
});
