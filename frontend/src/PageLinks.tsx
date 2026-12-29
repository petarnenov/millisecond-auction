import {
  EDITOR_ADDRESS,
  LEADERBOARD_ADDRESS,
  type Page,
} from './opening/address';
import './view/view.css';

const LINKS: readonly {
  readonly page: Page['kind'];
  readonly address: string;
  readonly text: string;
}[] = [
  { page: 'editor', address: EDITOR_ADDRESS, text: 'Write a strategy' },
  { page: 'leaderboard', address: LEADERBOARD_ADDRESS, text: 'Leaderboard' },
];

/** The links to the pages, without the current one. */
export function PageLinks({ current }: { readonly current: Page['kind'] }) {
  return (
    <nav className="page-links" aria-label="Pages">
      {LINKS.filter(({ page }) => page !== current).map(
        ({ page, address, text }) => (
          <a key={page} href={address}>
            {text}
          </a>
        ),
      )}
    </nav>
  );
}
