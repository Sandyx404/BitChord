// @vitest-environment happy-dom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const mockPlayTrack = vi.fn();
const mockPlayTracks = vi.fn();
const mockTogglePlay = vi.fn();

vi.mock('@/extension/useExtension', () => ({
  extensionQueryKey: ['extension', 'detect'] as const,
  useExtension: () => ({
    state: 'present',
    extension: {
      id: 'desktop-bridge',
      info: { version: '1.0.0', capabilities: ['yt', 'yt.auth', 'yt.stats'] },
    },
  }),
}));

vi.mock('@/extension/useYtAuth', () => ({
  useYtAuth: () => ({ signedIn: false }),
  ytAuthSnapshot: () => ({ signedIn: false }),
}));

vi.mock('@/state/player', () => ({
  usePlayer: (selector: (s: Record<string, unknown>) => unknown) =>
    selector({
      nowPlaying: null,
      status: 'idle',
      playTrack: mockPlayTrack,
      playTracks: mockPlayTracks,
      togglePlay: mockTogglePlay,
    }),
}));

vi.mock('@/data/music/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/data/music/api')>();
  return {
    ...actual,
    fetchSuggestions: vi.fn(async (q: string) => ({
      queries: q ? [{ text: `${q} live`, typed: q, rest: ' live' }] : [],
      items: q
        ? [
            {
              kind: 'artist',
              id: 'UCportishead',
              title: 'Portishead',
              subtitle: 'Artist',
              artists: [],
              album: null,
              thumbnail: null,
              wide: false,
              durationSec: null,
              explicit: false,
            },
          ]
        : [],
    })),
  };
});

vi.mock('@/data/music/rabbitHole', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/data/music/rabbitHole')>();
  return {
    ...actual,
    pickRandomSeedArtist: vi.fn(
      () =>
        new Promise((resolve) => {
          setTimeout(
            () =>
              resolve({
                id: 'UCrandom',
                name: 'RandomSeed',
                thumbnail: null,
                audienceText: '1M monthly audience',
                audienceCount: 1_000_000,
                hop: 0,
                viaArtistName: null,
                topTrack: null,
              }),
            200,
          );
        }),
    ),
    resolveSeedArtist: vi.fn(async (q: string) => {
      if (q.toLowerCase().includes('portishead')) {
        return {
          id: 'UCportishead',
          name: 'Portishead',
          thumbnail: null,
          audienceText: '3M monthly audience',
          audienceCount: 3_000_000,
          hop: 0,
          viaArtistName: null,
          topTrack: null,
        };
      }
      return null;
    }),
    digRabbitHole: vi.fn(async (seedId: string, depth: string) => ({
      seed: {
        id: seedId,
        name: seedId === 'UCportishead' ? 'Portishead' : seedId === 'UCbroadcast' ? 'Broadcast' : 'RandomSeed',
        thumbnail: null,
        audienceText: '3M monthly audience',
        audienceCount: 3_000_000,
        hop: 0,
        viaArtistName: null,
        topTrack: null,
      },
      depth,
      artists: [
        {
          id: 'UCbroadcast',
          name: 'Broadcast',
          thumbnail: null,
          audienceText: '400K monthly audience',
          audienceCount: 400_000,
          hop: depth === 'surface' ? 1 : 2,
          viaArtistName: 'Portishead',
          topTrack: {
            videoId: 'vid-broadcast',
            title: 'Come On Lets Go',
            artists: [{ name: 'Broadcast', id: 'UCbroadcast' }],
            album: null,
            durationSec: 200,
            explicit: false,
            thumbnail: null,
            index: null,
            plays: null,
          },
        },
      ],
    })),
  };
});

import NewPage from './NewPage';

describe('NewPage (Rabbit Hole Explore)', () => {
  let container: HTMLDivElement;
  let root: Root;
  let queryClient: QueryClient;

  beforeEach(() => {
    vi.clearAllMocks();
    sessionStorage.clear();
    localStorage.clear();
    container = document.createElement('div');
    document.body.appendChild(container);
    root = createRoot(container);
    queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    });
  });

  afterEach(async () => {
    await act(async () => {
      root.unmount();
    });
    container.remove();
  });

  async function renderPage() {
    await act(async () => {
      root.render(
        <QueryClientProvider client={queryClient}>
          <MemoryRouter>
            <NewPage />
          </MemoryRouter>
        </QueryClientProvider>,
      );
    });
  }

  it('allows searching immediately even while initial random seed is loading, and supports Dive Deeper + Save + Radio', async () => {
    await renderPage();

    const input = container.querySelector('input[aria-label="Search starting artist or song"]') as HTMLInputElement;
    expect(input).toBeTruthy();

    await act(async () => {
      const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!;
      setter.call(input, 'Portishead');
      input.dispatchEvent(new Event('input', { bubbles: true }));
    });

    const digBtn = Array.from(container.querySelectorAll('button')).find((b) => b.textContent?.includes('Dig'))!;
    expect(digBtn.disabled).toBe(false);

    await act(async () => {
      input.closest('form')!.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    });

    // Wait for query resolution
    await act(async () => {
      await new Promise((r) => setTimeout(r, 30));
    });

    expect(container.textContent).toContain('Portishead');
    expect(container.textContent).toContain('Broadcast');
    expect(container.textContent).toContain('Come On Lets Go');

    // Save artist
    const saveBtn = container.querySelector('button[title="Save artist"]') as HTMLButtonElement;
    await act(async () => {
      saveBtn.click();
    });
    expect(container.textContent).toContain('Saved (1)');

    // Play Radio
    const radioBtn = Array.from(container.querySelectorAll('button')).find((b) => b.textContent?.includes('Play Radio'))!;
    await act(async () => {
      radioBtn.click();
    });
    expect(mockPlayTracks).toHaveBeenCalledTimes(1);

    // Dive deeper
    const diveBtn = Array.from(container.querySelectorAll('button')).find((b) => b.textContent?.includes('Dive deeper'))!;
    await act(async () => {
      diveBtn.click();
    });
    await act(async () => {
      await new Promise((r) => setTimeout(r, 30));
    });

    // Breadcrumb trail should now have Portishead -> Broadcast
    expect(container.textContent).toContain('Path:');
    expect(container.textContent).toContain('Portishead');
    expect(container.textContent).toContain('Broadcast');
  });
});
