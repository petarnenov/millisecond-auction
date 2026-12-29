import { ArguslogErrorBoundary } from '@arguslog/sdk-react';
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { App, type AppPage } from './App';
import { installArguslog } from './arguslog';
import {
  matchAddress,
  requestedPage,
  tournamentAddress,
  type Page,
} from './opening/address';
import { openMatch } from './opening/openMatch';

installArguslog();

const container = document.getElementById('root');
if (!container) {
  throw new Error('index.html has no #root element');
}

// Opening a match may post a new one, so only the pages that show a match ask for it.
function pageOf(requested: Page): AppPage {
  switch (requested.kind) {
    case 'match':
    case 'opening':
      return { kind: 'match', opening: openMatch() };
    case 'editor':
      return {
        kind: 'editor',
        onStarted: (matchId) => {
          window.location.assign(matchAddress(matchId));
        },
        onEntered: (tournamentId) => {
          window.location.assign(tournamentAddress(tournamentId));
        },
      };
    case 'tournament':
    case 'leaderboard':
      return requested;
  }
}

const page = pageOf(requestedPage(new URL(window.location.href)));

createRoot(container).render(
  <StrictMode>
    <ArguslogErrorBoundary fallback={<p>Something went wrong.</p>}>
      <App {...page} />
    </ArguslogErrorBoundary>
  </StrictMode>,
);
