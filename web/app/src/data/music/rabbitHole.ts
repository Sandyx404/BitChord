import {
  fetchArtist,
  fetchHome,
  fetchLibrary,
  fetchSearch,
  fetchWatchNext,
} from './api';
import type { ArtistPage, MusicItem, Track } from './types';

export type DepthLevel = 'surface' | 'shallow' | 'mid' | 'deep' | 'abyss';

export interface DepthConfig {
  id: DepthLevel;
  label: string;
  shortDesc: string;
  hops: number;
}

export const DEPTH_LEVELS: readonly DepthConfig[] = [
  { id: 'surface', label: 'Surface', shortDesc: 'Closest matches & direct peers', hops: 1 },
  { id: 'shallow', label: 'Shallow', shortDesc: '1–2 hops from your starting point', hops: 2 },
  { id: 'mid', label: 'Mid', shortDesc: 'Deeper cuts & adjacent scenes', hops: 2 },
  { id: 'deep', label: 'Deep', shortDesc: 'Underground & lesser-known acts', hops: 3 },
  { id: 'abyss', label: 'Abyss', shortDesc: 'Obscure gems far from the surface', hops: 4 },
] as const;

export interface RabbitHoleArtist {
  id: string;
  name: string;
  thumbnail: string | null;
  audienceText: string | null;
  audienceCount: number | null;
  hop: number;
  viaArtistName: string | null;
  topTrack: Track | null;
}

export interface RabbitHoleResult {
  seed: RabbitHoleArtist;
  depth: DepthLevel;
  artists: RabbitHoleArtist[];
}

export interface SavedRabbitArtist {
  id: string;
  name: string;
  thumbnail: string | null;
  audienceText: string | null;
  savedAt: number;
}

const SAVED_KEY = 'bitchord:rabbit-hole:saved';
const MAX_RESULTS = 16;

/** In-memory cache of ArtistPage responses so sliding depth or diving back is instant. */
const artistCache = new Map<string, ArtistPage>();

async function getArtistCached(id: string): Promise<ArtistPage | null> {
  const cached = artistCache.get(id);
  if (cached) return cached;
  try {
    const page = await fetchArtist(id);
    artistCache.set(id, page);
    return page;
  } catch {
    return null;
  }
}

/** Parses strings like "206M monthly audience", "45.2K subscribers", "1,234 monthly listeners". */
export function parseAudienceCount(text: string | null | undefined): number | null {
  if (!text) return null;
  const match = text.replace(/,/g, '').match(/(\d+(?:\.\d+)?)\s*([KMB])?(?=\s|$)/i);
  if (!match) return null;
  const num = Number.parseFloat(match[1]!);
  if (!Number.isFinite(num)) return null;
  const unit = match[2]?.toUpperCase();
  if (unit === 'B') return Math.round(num * 1_000_000_000);
  if (unit === 'M') return Math.round(num * 1_000_000);
  if (unit === 'K') return Math.round(num * 1_000);
  return Math.round(num);
}

function toRabbitArtist(
  page: ArtistPage,
  hop: number,
  viaArtistName: string | null,
): RabbitHoleArtist {
  return {
    id: page.id,
    name: page.name,
    thumbnail: page.heroImage ?? page.topSongs[0]?.thumbnail ?? null,
    audienceText: page.audience,
    audienceCount: parseAudienceCount(page.audience),
    hop,
    viaArtistName,
    topTrack: page.topSongs[0] ?? null,
  };
}

function extractRelatedFromArtistPage(page: ArtistPage): MusicItem[] {
  const related: MusicItem[] = [];
  const seen = new Set<string>();
  for (const shelf of page.shelves) {
    const isArtistShelf =
      shelf.layout === 'circle' ||
      /similar|fans might|related/i.test(shelf.title) ||
      (shelf.items.length > 0 && shelf.items.every((i) => i.kind === 'artist'));
    if (!isArtistShelf) continue;
    for (const item of shelf.items) {
      if (item.kind === 'artist' && item.id && !seen.has(item.id)) {
        seen.add(item.id);
        related.push(item);
      }
    }
  }
  return related;
}

/** Fallback when an artist page has no "Fans might also like" shelf: mine artists from its top song's /next radio. */
async function extractRelatedFromWatchNext(page: ArtistPage): Promise<{ id: string; name: string; thumbnail: string | null }[]> {
  const seedTrack = page.topSongs[0];
  if (!seedTrack?.videoId) return [];
  try {
    const raw = (await fetchWatchNext(seedTrack.videoId, false)) as Record<string, unknown> | null;
    const found: { id: string; name: string; thumbnail: string | null }[] = [];
    const seen = new Set<string>([page.id]);
    const walk = (node: unknown) => {
      if (!node || typeof node !== 'object' || found.length >= 12) return;
      if (Array.isArray(node)) {
        for (const item of node) walk(item);
        return;
      }
      const obj = node as Record<string, unknown>;
      const runs = obj.runs as Array<{ text?: string; navigationEndpoint?: { browseEndpoint?: { browseId?: string } } }> | undefined;
      if (Array.isArray(runs)) {
        for (const run of runs) {
          const browseId = run.navigationEndpoint?.browseEndpoint?.browseId;
          const name = run.text?.trim();
          if (browseId?.startsWith('UC') && name && !seen.has(browseId)) {
            seen.add(browseId);
            found.push({ id: browseId, name, thumbnail: null });
          }
        }
      }
      for (const val of Object.values(obj)) {
        if (val && typeof val === 'object') walk(val);
      }
    };
    walk(raw);
    return found;
  } catch {
    return [];
  }
}

async function getNeighbors(
  page: ArtistPage,
): Promise<{ id: string; name: string; thumbnail: string | null }[]> {
  const direct = extractRelatedFromArtistPage(page).map((item) => ({
    id: item.id,
    name: item.title,
    thumbnail: item.thumbnail,
  }));
  if (direct.length >= 4) return direct;
  const fallback = await extractRelatedFromWatchNext(page);
  const seen = new Set(direct.map((d) => d.id));
  for (const f of fallback) {
    if (!seen.has(f.id)) {
      seen.add(f.id);
      direct.push(f);
    }
  }
  return direct;
}

async function mapLimit<T, R>(items: T[], limit: number, fn: (item: T) => Promise<R>): Promise<R[]> {
  const results: R[] = new Array(items.length);
  let nextIndex = 0;
  const workers = Array.from({ length: Math.min(limit, items.length) }, async () => {
    while (nextIndex < items.length) {
      const idx = nextIndex++;
      results[idx] = await fn(items[idx]!);
    }
  });
  await Promise.all(workers);
  return results;
}

/**
 * Resolves a free-text query (artist or song) into a YouTube Music artist channel ID.
 */
export async function resolveSeedArtist(query: string): Promise<RabbitHoleArtist | null> {
  const trimmed = query.trim();
  if (!trimmed) return null;
  const res = await fetchSearch(trimmed);

  // Prefer explicit artist results, then top result if it's an artist, then first artist ref on top/songs.
  const artistItem =
    res.artists[0] ??
    res.top.find((i) => i.kind === 'artist') ??
    null;

  if (artistItem?.id) {
    const page = await getArtistCached(artistItem.id);
    if (page) return toRabbitArtist(page, 0, null);
  }

  const ref =
    res.top.flatMap((i) => i.artists).find((a) => a.id) ??
    res.songs.flatMap((i) => i.artists).find((a) => a.id) ??
    null;

  if (ref?.id) {
    const page = await getArtistCached(ref.id);
    if (page) return toRabbitArtist(page, 0, null);
  }
  return null;
}

const FALLBACK_SEEDS = [
  'Khruangbin',
  'Portishead',
  'Nujabes',
  'Boards of Canada',
  'Men I Trust',
  'BadBadNotGood',
  'Stereolab',
  'Floating Points',
  'Tame Impala',
  'Fela Kuti',
  'Little Dragon',
  'Bonobo',
];

/** Picks a random artist from the user's library/home feed or a curated fallback list. */
export async function pickRandomSeedArtist(excludeId?: string | null): Promise<RabbitHoleArtist | null> {
  const candidateIds: string[] = [];

  try {
    const lib = await fetchLibrary('artists');
    const libItems = [...lib.data.grid, ...lib.data.shelves.flatMap((s) => s.items)];
    for (const item of libItems) {
      if (item.kind === 'artist' && item.id && item.id !== excludeId) {
        candidateIds.push(item.id);
      }
    }
  } catch {
    // Not signed in or library unavailable; fall through.
  }

  if (candidateIds.length === 0) {
    try {
      const home = await fetchHome();
      for (const shelf of home.data) {
        for (const item of shelf.items) {
          const id = item.kind === 'artist' ? item.id : item.artists.find((a) => a.id)?.id;
          if (id && id !== excludeId) candidateIds.push(id);
        }
      }
    } catch {
      // Fall through to curated list.
    }
  }

  if (candidateIds.length > 0) {
    const chosen = candidateIds[Math.floor(Math.random() * candidateIds.length)]!;
    const page = await getArtistCached(chosen);
    if (page) return toRabbitArtist(page, 0, null);
  }

  const shuffled = [...FALLBACK_SEEDS].sort(() => Math.random() - 0.5);
  for (const name of shuffled) {
    const resolved = await resolveSeedArtist(name);
    if (resolved && resolved.id !== excludeId) return resolved;
  }
  return null;
}

interface DiscoveredNode {
  id: string;
  name: string;
  thumbnail: string | null;
  hop: number;
  viaArtistName: string;
}

/**
 * Traverses the artist similarity graph from [seedArtistId] to the requested [depth].
 * Higher depths walk further hops and prioritize smaller/less-mainstream artists.
 */
export async function digRabbitHole(
  seedArtistId: string,
  depth: DepthLevel,
): Promise<RabbitHoleResult> {
  const seedPage = await getArtistCached(seedArtistId);
  if (!seedPage) {
    throw new Error('Could not load the starting artist.');
  }

  const seed = toRabbitArtist(seedPage, 0, null);
  const visited = new Set<string>([seedPage.id]);
  const pool: DiscoveredNode[] = [];

  const hop1Raw = await getNeighbors(seedPage);
  const hop1: DiscoveredNode[] = [];
  for (const n of hop1Raw) {
    if (!visited.has(n.id)) {
      visited.add(n.id);
      const node: DiscoveredNode = { ...n, hop: 1, viaArtistName: seedPage.name };
      hop1.push(node);
      pool.push(node);
    }
  }

  const targetHops = DEPTH_LEVELS.find((d) => d.id === depth)?.hops ?? 1;

  // Walk hop 2..targetHops
  let frontier = hop1;
  for (let hop = 2; hop <= targetHops && frontier.length > 0; hop++) {
    // Expand a diverse subset of the frontier (skip the very top mainstream ones on deeper hops).
    const expandCandidates =
      hop >= 3 && frontier.length > 4
        ? frontier.slice(Math.floor(frontier.length / 3)).slice(0, 5)
        : frontier.slice(0, 5);

    const frontierPages = await mapLimit(expandCandidates, 4, async (node) => ({
      node,
      page: await getArtistCached(node.id),
    }));

    const nextFrontier: DiscoveredNode[] = [];
    for (const { node, page } of frontierPages) {
      if (!page) continue;
      const neighbors = await getNeighbors(page);
      for (const n of neighbors) {
        if (!visited.has(n.id)) {
          visited.add(n.id);
          const child: DiscoveredNode = {
            ...n,
            hop,
            viaArtistName: page.name || node.name,
          };
          nextFrontier.push(child);
          pool.push(child);
        }
      }
    }
    frontier = nextFrontier;
  }

  // Pick candidate slice depending on depth before hydrating full ArtistPage (topTrack + audience).
  let selectedNodes: DiscoveredNode[];
  if (depth === 'surface') {
    selectedNodes = pool.filter((n) => n.hop === 1).slice(0, MAX_RESULTS);
  } else if (depth === 'shallow') {
    const h2 = pool.filter((n) => n.hop === 2);
    const h1Tail = pool.filter((n) => n.hop === 1).slice(4);
    selectedNodes = [...h2.slice(0, 12), ...h1Tail].slice(0, MAX_RESULTS);
  } else if (depth === 'mid') {
    const h2 = pool.filter((n) => n.hop === 2);
    selectedNodes = (h2.length >= 8 ? h2 : pool).slice(0, MAX_RESULTS + 6);
  } else if (depth === 'deep') {
    const h3 = pool.filter((n) => n.hop >= 3);
    const h2 = pool.filter((n) => n.hop === 2);
    selectedNodes = [...h3, ...h2].slice(0, MAX_RESULTS + 8);
  } else {
    // Abyss: furthest hops first
    const deepest = pool.filter((n) => n.hop >= 3).reverse();
    const mid = pool.filter((n) => n.hop === 2).reverse();
    selectedNodes = [...deepest, ...mid, ...pool].slice(0, MAX_RESULTS + 10);
  }

  const hydrated = await mapLimit(selectedNodes, 5, async (node) => {
    const page = await getArtistCached(node.id);
    if (!page) {
      return {
        id: node.id,
        name: node.name,
        thumbnail: node.thumbnail,
        audienceText: null,
        audienceCount: null,
        hop: node.hop,
        viaArtistName: node.viaArtistName,
        topTrack: null,
      } satisfies RabbitHoleArtist;
    }
    return toRabbitArtist(page, node.hop, node.viaArtistName);
  });

  // Rank according to depth: deep & abyss push smaller-audience artists to the top.
  const ranked = [...hydrated].sort((a, b) => {
    if (depth === 'surface') {
      return a.hop - b.hop;
    }
    if (depth === 'deep' || depth === 'abyss') {
      if (b.hop !== a.hop) return b.hop - a.hop;
      const audA = a.audienceCount ?? Number.MAX_SAFE_INTEGER;
      const audB = b.audienceCount ?? Number.MAX_SAFE_INTEGER;
      return audA - audB;
    }
    if (depth === 'mid') {
      const audA = a.audienceCount ?? Number.MAX_SAFE_INTEGER;
      const audB = b.audienceCount ?? Number.MAX_SAFE_INTEGER;
      // Prefer mid-sized artists over mega-stars
      return Math.abs(audA - 500_000) - Math.abs(audB - 500_000);
    }
    return a.hop - b.hop;
  });

  return {
    seed,
    depth,
    artists: ranked.slice(0, MAX_RESULTS),
  };
}

export function loadSavedRabbitArtists(): SavedRabbitArtist[] {
  try {
    const raw = localStorage.getItem(SAVED_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function toggleSavedRabbitArtist(artist: Pick<RabbitHoleArtist, 'id' | 'name' | 'thumbnail' | 'audienceText'>): SavedRabbitArtist[] {
  const current = loadSavedRabbitArtists();
  const exists = current.some((a) => a.id === artist.id);
  const next = exists
    ? current.filter((a) => a.id !== artist.id)
    : [
        {
          id: artist.id,
          name: artist.name,
          thumbnail: artist.thumbnail,
          audienceText: artist.audienceText,
          savedAt: Date.now(),
        },
        ...current,
      ];
  try {
    localStorage.setItem(SAVED_KEY, JSON.stringify(next));
  } catch {
    // Ignore storage quota or private-mode errors.
  }
  return next;
}
