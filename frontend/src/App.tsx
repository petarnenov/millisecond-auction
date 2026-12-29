import { lazy, Suspense, useEffect, useState } from 'react';
import { EDITOR_ADDRESS } from './opening/address';
import type { Opening } from './opening/openMatch';
import { MatchView } from './view/MatchView';

// Loaded on demand, so that the match page does not download Monaco.
const StrategyEditor = lazy(async () => {
  const { StrategyEditor } = await import('./editor/StrategyEditor');
  return { default: StrategyEditor };
});

type PageProps =
  | { readonly opening: Promise<Opening> }
  | { readonly onStarted: (matchId: string) => void };

export function App(page: PageProps) {
  return (
    <main>
      <h1>Millisecond Auction</h1>
      {'opening' in page ? (
        <>
          <p className="page-link">
            <a href={EDITOR_ADDRESS}>Write a strategy</a>
          </p>
          <OpenedMatch opening={page.opening} />
        </>
      ) : (
        <Suspense fallback={<p>Opening the editor.</p>}>
          <StrategyEditor onStarted={page.onStarted} />
        </Suspense>
      )}
    </main>
  );
}

function OpenedMatch({ opening }: { readonly opening: Promise<Opening> }) {
  const [opened, setOpened] = useState<Opening>();

  useEffect(() => {
    let mounted = true;
    void opening.then((outcome) => {
      if (mounted) setOpened(outcome);
    });
    return () => {
      mounted = false;
    };
  }, [opening]);

  if (!opened) return <p>Opening a match.</p>;
  if (opened.kind === 'failed') {
    return <p>A match could not be opened. Reload the page to try again.</p>;
  }
  return <MatchView matchId={opened.matchId} />;
}
