import { ArguslogErrorBoundary } from '@arguslog/sdk-react';
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { App } from './App';
import { installArguslog } from './arguslog';
import { asksForEditor, matchAddress } from './opening/address';
import { openMatch } from './opening/openMatch';

installArguslog();

const container = document.getElementById('root');
if (!container) {
  throw new Error('index.html has no #root element');
}

// Opening a match may post a new one, so the editor page never asks for it.
const page = asksForEditor(new URL(window.location.href)) ? (
  <App
    onStarted={(matchId) => {
      window.location.assign(matchAddress(matchId));
    }}
  />
) : (
  <App opening={openMatch()} />
);

createRoot(container).render(
  <StrictMode>
    <ArguslogErrorBoundary fallback={<p>Something went wrong.</p>}>
      {page}
    </ArguslogErrorBoundary>
  </StrictMode>,
);
