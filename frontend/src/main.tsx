import { ArguslogErrorBoundary } from '@arguslog/sdk-react';
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { App } from './App';
import { installArguslog } from './arguslog';
import { openMatch } from './opening/openMatch';

installArguslog();

const container = document.getElementById('root');
if (!container) {
  throw new Error('index.html has no #root element');
}

createRoot(container).render(
  <StrictMode>
    <ArguslogErrorBoundary fallback={<p>Something went wrong.</p>}>
      <App opening={openMatch()} />
    </ArguslogErrorBoundary>
  </StrictMode>,
);
