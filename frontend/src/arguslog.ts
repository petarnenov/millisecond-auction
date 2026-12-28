import { init } from '@arguslog/sdk-react';

let installed = false;

/** Does nothing without VITE_ARGUSLOG_DSN, so the app also runs without error tracking. */
export function installArguslog(): void {
  if (installed) return;
  const dsn = import.meta.env.VITE_ARGUSLOG_DSN;
  if (!dsn) return;

  init({
    dsn,
    environment: import.meta.env.MODE,
    release: import.meta.env.VITE_APP_RELEASE,
    integrations: ['globalHandlers', 'autoBreadcrumbs'],
  });
  installed = true;
}
