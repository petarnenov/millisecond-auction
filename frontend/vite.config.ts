import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

export default defineConfig({
  plugins: [react()],
  test: {
    environment: 'jsdom',
    // Keeps a DSN of .env.local out of the tests, which must not report events.
    env: { VITE_ARGUSLOG_DSN: '' },
  },
});
