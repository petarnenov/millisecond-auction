import { ArguslogErrorBoundary } from '@arguslog/sdk-react';
import { lazy, Suspense } from 'react';
import type { ArenaProps } from './Arena';
import './arena.css';

// Loaded on demand, so that the tables do not wait for the 3D libraries.
const Arena = lazy(async () => {
  const { Arena } = await import('./Arena');
  return { default: Arena };
});

/** The arena with its own boundary: whatever fails in it, the rest of the page keeps working. */
export function ArenaPanel(props: ArenaProps) {
  return (
    <div className="arena-panel">
      <ArguslogErrorBoundary
        fallback={
          <p className="arena-note">
            The 3D arena cannot be shown here. The tables show the whole match.
          </p>
        }
      >
        <Suspense fallback={<p className="arena-note">Opening the arena.</p>}>
          <Arena {...props} />
        </Suspense>
      </ArguslogErrorBoundary>
    </div>
  );
}
