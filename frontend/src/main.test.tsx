import { screen } from '@testing-library/react';
import { act } from 'react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';

beforeEach(() => {
  vi.resetModules();
  vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', true);
});

afterEach(() => {
  vi.unstubAllGlobals();
  document.body.replaceChildren();
});

test('mounts the application in the root element', async () => {
  document.body.innerHTML = '<div id="root"></div>';

  await act(() => import('./main'));

  expect(
    screen.getByRole('heading', { name: 'Millisecond Auction' }),
  ).toBeDefined();
});

test('fails when the page has no root element', async () => {
  await expect(import('./main')).rejects.toThrow(
    'index.html has no #root element',
  );
});
