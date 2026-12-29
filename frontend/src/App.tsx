import { useEffect, useState } from 'react';
import type { Opening } from './opening/openMatch';
import { MatchView } from './view/MatchView';

export function App({ opening }: { readonly opening: Promise<Opening> }) {
  return (
    <main>
      <h1>Millisecond Auction</h1>
      <OpenedMatch opening={opening} />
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
