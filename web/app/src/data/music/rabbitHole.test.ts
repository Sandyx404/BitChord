import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { ArtistPage } from './types';

vi.mock('./api', () => ({
  fetchArtist: vi.fn(),
  fetchHome: vi.fn(),
  fetchLibrary: vi.fn(),
  fetchSearch: vi.fn(),
  fetchWatchNext: vi.fn(),
}));

import { fetchArtist } from './api';
import { digRabbitHole, parseAudienceCount } from './rabbitHole';

function makeArtist(
  id: string,
  name: string,
  audience: string | null,
  relatedIds: { id: string; name: string }[],
): ArtistPage {
  return {
    id,
    name,
    description: null,
    heroImage: `https://example.com/${id}.jpg`,
    audience,
    topSongs: [
      {
        videoId: `vid-${id}`,
        title: `${name} Hit`,
        artists: [{ name, id }],
        album: null,
        durationSec: 200,
        explicit: false,
        thumbnail: null,
        index: null,
        plays: null,
      },
    ],
    topSongsSeeAll: null,
    shelves: [
      {
        title: 'Fans might also like',
        strapline: null,
        layout: 'circle',
        seeAll: null,
        items: relatedIds.map((r) => ({
          kind: 'artist',
          id: r.id,
          title: r.name,
          subtitle: 'Artist',
          artists: [],
          album: null,
          thumbnail: null,
          wide: false,
          durationSec: null,
          explicit: false,
        })),
      },
    ],
  };
}

describe('parseAudienceCount', () => {
  it('parses K, M, B and plain numbers', () => {
    expect(parseAudienceCount('206M monthly audience')).toBe(206_000_000);
    expect(parseAudienceCount('45.2K subscribers')).toBe(45_200);
    expect(parseAudienceCount('1,234 monthly listeners')).toBe(1234);
    expect(parseAudienceCount(null)).toBeNull();
  });
});

describe('digRabbitHole', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    const graph: Record<string, ArtistPage> = {
      UCseed: makeArtist('UCseed', 'Seed', '10M monthly audience', [
        { id: 'UCmainstream', name: 'Mainstream' },
        { id: 'UCpeer', name: 'Peer' },
      ]),
      UCmainstream: makeArtist('UCmainstream', 'Mainstream', '50M monthly audience', [
        { id: 'UCmid', name: 'MidAct' },
      ]),
      UCpeer: makeArtist('UCpeer', 'Peer', '2M monthly audience', [
        { id: 'UCunderground', name: 'Underground' },
      ]),
      UCmid: makeArtist('UCmid', 'MidAct', '400K monthly audience', [
        { id: 'UCabyss', name: 'AbyssGem' },
      ]),
      UCunderground: makeArtist('UCunderground', 'Underground', '80K monthly audience', [
        { id: 'UCabyss', name: 'AbyssGem' },
      ]),
      UCabyss: makeArtist('UCabyss', 'AbyssGem', '5K monthly audience', []),
    };

    vi.mocked(fetchArtist).mockImplementation(async (id: string) => {
      const page = graph[id];
      if (!page) throw new Error(`Missing ${id}`);
      return page;
    });
  });

  it('returns direct neighbors at surface depth', async () => {
    const res = await digRabbitHole('UCseed', 'surface');
    expect(res.seed.id).toBe('UCseed');
    expect(res.artists.map((a) => a.id)).toEqual(['UCmainstream', 'UCpeer']);
  });

  it('walks deeper hops and prioritizes smaller artists at abyss depth', async () => {
    const res = await digRabbitHole('UCseed', 'abyss');
    expect(res.artists[0]?.id).toBe('UCabyss');
    expect(res.artists[0]?.hop).toBe(3);
  });
});
