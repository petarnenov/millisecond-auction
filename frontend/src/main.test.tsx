import { screen } from '@testing-library/react';
import { act } from 'react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';

beforeEach(() => {
  vi.resetModules();
  vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', true);
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.doUnmock('./App');
  vi.restoreAllMocks();
  document.body.replaceChildren();
});

test('mounts the application in the root element', async () => {
  document.body.innerHTML = '<div id="root"></div>';

  await act(() => import('./main'));

  expect(
    screen.getByRole('heading', { name: 'Millisecond Auction' }),
  ).toBeDefined();
});

test('shows a fallback when the application fails to render', async () => {
  vi.spyOn(console, 'error').mockImplementation(() => undefined);
  vi.doMock('./App', () => ({
    App: () => {
      throw new Error('render failure');
    },
  }));
  document.body.innerHTML = '<div id="root"></div>';

  await act(() => import('./main'));

  expect(screen.getByText('Something went wrong.')).toBeDefined();
});

test('fails when the page has no root element', async () => {
  await expect(import('./main')).rejects.toThrow(
    'index.html has no #root element',
  );
});
