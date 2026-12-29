import { lazy, Suspense, useEffect, useState } from 'react';
import { LeaderboardView } from './leaderboard/LeaderboardView';
import type { Opening } from './opening/openMatch';
import { PageLinks } from './PageLinks';
import { TournamentView } from './tournament/TournamentView';
import { MatchView } from './view/MatchView';

// Loaded on demand, so that the match page does not download Monaco.
const StrategyEditor = lazy(async () => {
  const { StrategyEditor } = await import('./editor/StrategyEditor');
  return { default: StrategyEditor };
});

export type AppPage =
  | { readonly kind: 'match'; readonly opening: Promise<Opening> }
  | { readonly kind: 'tournament'; readonly tournamentId: string }
  | { readonly kind: 'leaderboard' }
  | {
      readonly kind: 'editor';
      readonly onStarted: (matchId: string) => void;
      readonly onEntered: (tournamentId: string) => void;
    };

export function App(page: AppPage) {
  return (
    <main>
      <h1>Millisecond Auction</h1>
      <PageLinks current={page.kind} />
      {contentOf(page)}
    </main>
  );
}

function contentOf(page: AppPage) {
  switch (page.kind) {
    case 'match':
      return <OpenedMatch opening={page.opening} />;
    case 'tournament':
      return <TournamentView tournamentId={page.tournamentId} />;
    case 'leaderboard':
      return <LeaderboardView />;
    case 'editor':
      return (
        <Suspense fallback={<p>Opening the editor.</p>}>
          <StrategyEditor
            onStarted={page.onStarted}
            onEntered={page.onEntered}
          />
        </Suspense>
      );
  }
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
