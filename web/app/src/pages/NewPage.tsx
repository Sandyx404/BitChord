import { useEffect, useMemo, useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import {
  ArrowDownRight,
  Compass,
  Heart,
  Loader2,
  Pause,
  Play,
  Radio,
  Search,
  Shuffle,
  Sparkles,
} from 'lucide-react';
import { PageHeader } from '@/components/PageHeader';
import { Artwork } from '@/components/music/Artwork';
import { LoadError, NeedsExtension } from '@/components/music/States';
import { useRabbitHole, useSuggestions, useYouTubeReady } from '@/data/music/queries';
import {
  DEPTH_LEVELS,
  loadSavedRabbitArtists,
  pickRandomSeedArtist,
  resolveSeedArtist,
  toggleSavedRabbitArtist,
  type DepthLevel,
  type RabbitHoleArtist,
  type SavedRabbitArtist,
} from '@/data/music/rabbitHole';
import type { MusicItem, Track } from '@/data/music/types';
import { sizedArtwork } from '@/lib/artwork';
import { usePlayer } from '@/state/player';

interface TrailNode {
  id: string;
  name: string;
}

const SESSION_STATE_KEY = 'bitchord:rabbit-hole:session';

interface SessionState {
  seedId: string | null;
  depth: DepthLevel;
  trail: TrailNode[];
}

function loadSessionState(): SessionState {
  try {
    const raw = sessionStorage.getItem(SESSION_STATE_KEY);
    if (!raw) return { seedId: null, depth: 'mid', trail: [] };
    const parsed = JSON.parse(raw) as Partial<SessionState>;
    const validDepth = DEPTH_LEVELS.some((d) => d.id === parsed.depth) ? parsed.depth! : 'mid';
    return {
      seedId: typeof parsed.seedId === 'string' ? parsed.seedId : null,
      depth: validDepth,
      trail: Array.isArray(parsed.trail) ? parsed.trail : [],
    };
  } catch {
    return { seedId: null, depth: 'mid', trail: [] };
  }
}

/** Explore: Rabbit Hole interactive music discovery & depth-based artist graph. */
export default function NewPage() {
  const { ready, missing } = useYouTubeReady();
  const initial = useMemo(() => loadSessionState(), []);

  const [seedId, setSeedId] = useState<string | null>(initial.seedId);
  const [depth, setDepth] = useState<DepthLevel>(initial.depth);
  const [trail, setTrail] = useState<TrailNode[]>(initial.trail);
  const [query, setQuery] = useState('');
  const [suggestionsOpen, setSuggestionsOpen] = useState(false);
  const [searching, setSearching] = useState(false);
  const [autoPicking, setAutoPicking] = useState(false);
  const [resolveError, setResolveError] = useState<string | null>(null);
  const [showSaved, setShowSaved] = useState(false);
  const [savedArtists, setSavedArtists] = useState<SavedRabbitArtist[]>(() => loadSavedRabbitArtists());
  const [radioActive, setRadioActive] = useState(false);

  // Monotonic sequence so a user search always supersedes any background auto-pick.
  const requestSeqRef = useRef(0);
  const didAutoPickRef = useRef(false);
  const searchBoxRef = useRef<HTMLDivElement>(null);

  const nowPlaying = usePlayer((s) => s.nowPlaying);
  const status = usePlayer((s) => s.status);
  const playTrack = usePlayer((s) => s.playTrack);
  const playTracks = usePlayer((s) => s.playTracks);
  const togglePlay = usePlayer((s) => s.togglePlay);

  const hole = useRabbitHole(seedId, depth);
  const suggestions = useSuggestions(suggestionsOpen && query.trim().length > 0 ? query : '');

  useEffect(() => {
    try {
      sessionStorage.setItem(SESSION_STATE_KEY, JSON.stringify({ seedId, depth, trail }));
    } catch {
      // Ignore storage quota errors.
    }
  }, [seedId, depth, trail]);

  // Close suggestions dropdown on outside click.
  useEffect(() => {
    const onPointerDown = (e: MouseEvent) => {
      if (searchBoxRef.current && !searchBoxRef.current.contains(e.target as Node)) {
        setSuggestionsOpen(false);
      }
    };
    document.addEventListener('mousedown', onPointerDown);
    return () => document.removeEventListener('mousedown', onPointerDown);
  }, []);

  // Auto-pick a starting artist once on first visit when YouTube bridge is ready (non-blocking).
  useEffect(() => {
    if (!ready || seedId || didAutoPickRef.current) return;
    didAutoPickRef.current = true;
    const seq = ++requestSeqRef.current;
    setAutoPicking(true);
    pickRandomSeedArtist()
      .then((artist) => {
        if (requestSeqRef.current !== seq) return;
        if (artist) {
          setSeedId(artist.id);
          setTrail([{ id: artist.id, name: artist.name }]);
        }
      })
      .catch(() => {
        // User can always search manually.
      })
      .finally(() => {
        if (requestSeqRef.current === seq) setAutoPicking(false);
      });
  }, [ready, seedId]);

  const depthIndex = Math.max(0, DEPTH_LEVELS.findIndex((d) => d.id === depth));
  const currentDepthConfig = DEPTH_LEVELS[depthIndex] ?? DEPTH_LEVELS[2]!;
  const savedSet = useMemo(() => new Set(savedArtists.map((a) => a.id)), [savedArtists]);

  async function runSearch(searchText: string) {
    const trimmed = searchText.trim();
    if (!trimmed) return;
    didAutoPickRef.current = true;
    const seq = ++requestSeqRef.current;
    setAutoPicking(false);
    setSearching(true);
    setSuggestionsOpen(false);
    setResolveError(null);
    setShowSaved(false);
    try {
      const artist = await resolveSeedArtist(trimmed);
      if (requestSeqRef.current !== seq) return;
      if (!artist) {
        setResolveError(`No artist found for "${trimmed}". Try another artist or song name.`);
        return;
      }
      setSeedId(artist.id);
      setTrail([{ id: artist.id, name: artist.name }]);
      setRadioActive(false);
    } catch (err) {
      if (requestSeqRef.current !== seq) return;
      setResolveError(err instanceof Error ? err.message : 'Search failed.');
    } finally {
      if (requestSeqRef.current === seq) setSearching(false);
    }
  }

  function handleSearchSubmit(e: FormEvent) {
    e.preventDefault();
    void runSearch(query);
  }

  function handlePickSuggestionItem(item: MusicItem) {
    didAutoPickRef.current = true;
    setSuggestionsOpen(false);
    setShowSaved(false);
    setResolveError(null);
    setRadioActive(false);
    if (item.kind === 'artist' && item.id) {
      requestSeqRef.current++;
      setAutoPicking(false);
      setSearching(false);
      setQuery(item.title);
      setSeedId(item.id);
      setTrail([{ id: item.id, name: item.title }]);
      return;
    }
    const artistRef = item.artists.find((a) => a.id);
    if (artistRef?.id) {
      requestSeqRef.current++;
      setAutoPicking(false);
      setSearching(false);
      setQuery(artistRef.name);
      setSeedId(artistRef.id);
      setTrail([{ id: artistRef.id, name: artistRef.name }]);
      return;
    }
    setQuery(item.title);
    void runSearch(item.title);
  }

  async function handleSurpriseMe() {
    didAutoPickRef.current = true;
    const seq = ++requestSeqRef.current;
    setAutoPicking(false);
    setSearching(true);
    setSuggestionsOpen(false);
    setResolveError(null);
    setShowSaved(false);
    try {
      const artist = await pickRandomSeedArtist(seedId);
      if (requestSeqRef.current !== seq) return;
      if (!artist) {
        setResolveError('Could not pick a random artist right now.');
        return;
      }
      setSeedId(artist.id);
      setTrail([{ id: artist.id, name: artist.name }]);
      setQuery('');
      setRadioActive(false);
    } catch (err) {
      if (requestSeqRef.current !== seq) return;
      setResolveError(err instanceof Error ? err.message : 'Could not pick a random artist.');
    } finally {
      if (requestSeqRef.current === seq) setSearching(false);
    }
  }

  function handleDiveDeeper(artist: RabbitHoleArtist) {
    setShowSaved(false);
    setResolveError(null);
    setSeedId(artist.id);
    setTrail((prev) => {
      const existingIdx = prev.findIndex((n) => n.id === artist.id);
      if (existingIdx >= 0) return prev.slice(0, existingIdx + 1);
      return [...prev, { id: artist.id, name: artist.name }];
    });
  }

  function handleJumpTrail(node: TrailNode, index: number) {
    setShowSaved(false);
    setResolveError(null);
    setSeedId(node.id);
    setTrail((prev) => prev.slice(0, index + 1));
  }

  function handleToggleSave(artist: Pick<RabbitHoleArtist, 'id' | 'name' | 'thumbnail' | 'audienceText'>) {
    setSavedArtists(toggleSavedRabbitArtist(artist));
  }

  function handlePreviewTrack(artist: RabbitHoleArtist) {
    const track = artist.topTrack;
    if (!track) return;
    if (nowPlaying?.videoId === track.videoId) {
      togglePlay();
      return;
    }
    setRadioActive(false);
    playTrack(track, {
      title: `Rabbit Hole: ${artist.name}`,
      type: 'other',
      id: `rabbit:${artist.id}`,
    });
  }

  function handleStartRadio() {
    const artists = hole.data?.artists ?? [];
    const tracks: Track[] = artists
      .map((a) => a.topTrack)
      .filter((t): t is Track => Boolean(t && t.videoId));
    if (tracks.length === 0) return;
    setRadioActive(true);
    playTracks(tracks, 0, {
      title: `Rabbit Hole Radio · ${hole.data?.seed.name ?? 'Explore'} (${currentDepthConfig.label})`,
      type: 'other',
      id: `rabbit-radio:${seedId}:${depth}`,
    });
  }

  if (missing) {
    return (
      <>
        <PageHeader title="Explore" />
        <NeedsExtension />
      </>
    );
  }

  const suggestionQueries = suggestions.data?.queries ?? [];
  const suggestionItems = suggestions.data?.items ?? [];
  const showDropdown =
    suggestionsOpen &&
    query.trim().length > 0 &&
    (suggestionQueries.length > 0 || suggestionItems.length > 0);

  const seedArtist = hole.data?.seed;
  const discovered = hole.data?.artists ?? [];
  const isLoadingGrid = searching || autoPicking || (Boolean(seedId) && hole.isPending);

  return (
    <div className="pb-12">
      <PageHeader title="Explore" />

      <div className="mx-(--body-gutter) mt-4 space-y-5">
        {/* Control Panel: Search, Surprise Me, Depth Slider, Radio & Saved Crate */}
        <section className="rounded-2xl border border-white/10 bg-white/[0.04] p-5 backdrop-blur-md">
          <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
            <div ref={searchBoxRef} className="relative flex-1">
              <form onSubmit={handleSearchSubmit} className="flex items-center gap-2">
                <div className="relative flex-1">
                  <Search className="pointer-events-none absolute top-1/2 left-3.5 size-4 -translate-y-1/2 text-secondary" />
                  <input
                    type="text"
                    value={query}
                    onFocus={() => setSuggestionsOpen(true)}
                    onChange={(e) => {
                      setQuery(e.target.value);
                      setSuggestionsOpen(true);
                    }}
                    placeholder="Start from any artist or song (e.g. Portishead, Nujabes)..."
                    aria-label="Search starting artist or song"
                    className="h-10 w-full rounded-xl border border-white/10 bg-black/25 pr-3 pl-10 text-sm text-primary placeholder:text-secondary focus:border-white/30 focus:outline-none"
                  />
                </div>
                <button
                  type="submit"
                  disabled={!query.trim() || !ready}
                  className="inline-flex h-10 shrink-0 items-center gap-2 rounded-xl bg-white px-4 text-sm font-semibold text-black transition hover:bg-white/90 disabled:opacity-45"
                >
                  {searching ? <Loader2 className="size-4 animate-spin" /> : <Compass className="size-4" />}
                  Dig
                </button>
                <button
                  type="button"
                  onClick={handleSurpriseMe}
                  disabled={!ready}
                  title="Pick a random starting artist"
                  className="inline-flex h-10 shrink-0 items-center gap-2 rounded-xl border border-white/15 bg-white/8 px-3.5 text-sm font-medium text-primary transition hover:bg-white/14 disabled:opacity-45"
                >
                  <Shuffle className="size-4" />
                  <span className="hidden sm:inline">Surprise me</span>
                </button>
              </form>

              {showDropdown && (
                <div
                  role="listbox"
                  className="absolute top-12 right-0 left-0 z-30 max-h-80 overflow-y-auto rounded-xl border border-white/15 bg-neutral-900/95 p-1.5 shadow-2xl backdrop-blur-xl"
                >
                  {suggestionQueries.map((q) => (
                    <button
                      key={`q:${q.text}`}
                      type="button"
                      onClick={() => {
                        setQuery(q.text);
                        void runSearch(q.text);
                      }}
                      className="flex w-full items-center gap-2.5 rounded-lg px-3 py-2 text-left text-sm text-primary hover:bg-white/10"
                    >
                      <Search className="size-3.5 shrink-0 text-secondary" />
                      <span className="truncate">
                        {q.typed}
                        <span className="text-secondary">{q.rest}</span>
                      </span>
                    </button>
                  ))}
                  {suggestionItems.map((item) => (
                    <button
                      key={`item:${item.kind}:${item.id}`}
                      type="button"
                      onClick={() => handlePickSuggestionItem(item)}
                      className="flex w-full items-center gap-3 rounded-lg px-3 py-2 text-left hover:bg-white/10"
                    >
                      <Artwork
                        src={item.thumbnail}
                        displayWidth={32}
                        radius={item.kind === 'artist' ? '50%' : '6px'}
                      />
                      <div className="min-w-0 flex-1">
                        <div className="truncate text-sm font-medium text-primary">{item.title}</div>
                        <div className="truncate text-xs text-secondary">{item.subtitle}</div>
                      </div>
                    </button>
                  ))}
                </div>
              )}
            </div>

            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                onClick={handleStartRadio}
                disabled={discovered.every((a) => !a.topTrack)}
                className={`inline-flex h-10 items-center gap-2 rounded-xl px-3.5 text-sm font-medium transition disabled:opacity-45 ${
                  radioActive
                    ? 'bg-emerald-500/20 text-emerald-300 ring-1 ring-emerald-400/40'
                    : 'border border-white/15 bg-white/8 text-primary hover:bg-white/14'
                }`}
              >
                <Radio className="size-4" />
                {radioActive ? 'Radio Playing' : 'Play Radio'}
              </button>

              <button
                type="button"
                onClick={() => setShowSaved((s) => !s)}
                className={`inline-flex h-10 items-center gap-2 rounded-xl px-3.5 text-sm font-medium transition ${
                  showSaved
                    ? 'bg-rose-500/20 text-rose-200 ring-1 ring-rose-400/40'
                    : 'border border-white/15 bg-white/8 text-primary hover:bg-white/14'
                }`}
              >
                <Heart className={`size-4 ${showSaved ? 'fill-current' : ''}`} />
                Saved ({savedArtists.length})
              </button>
            </div>
          </div>

          {/* Depth Slider */}
          <div className="mt-5 border-t border-white/10 pt-4">
            <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
              <div className="flex items-center gap-2 text-sm font-medium text-primary">
                <Sparkles className="size-4 text-secondary" />
                <span>Depth:</span>
                <span className="rounded-md bg-white/12 px-2 py-0.5 text-xs font-semibold tracking-wide uppercase">
                  {currentDepthConfig.label}
                </span>
              </div>
              <span className="text-xs text-secondary">{currentDepthConfig.shortDesc}</span>
            </div>

            <input
              type="range"
              min={0}
              max={DEPTH_LEVELS.length - 1}
              step={1}
              value={depthIndex}
              onChange={(e) => {
                const next = DEPTH_LEVELS[Number(e.target.value)];
                if (next) {
                  setDepth(next.id);
                  setShowSaved(false);
                }
              }}
              aria-label="Rabbit hole depth"
              className="w-full cursor-pointer accent-white"
            />

            <div className="mt-1.5 grid grid-cols-5 gap-1 text-center">
              {DEPTH_LEVELS.map((lvl) => {
                const active = lvl.id === depth;
                return (
                  <button
                    key={lvl.id}
                    type="button"
                    onClick={() => {
                      setDepth(lvl.id);
                      setShowSaved(false);
                    }}
                    className={`rounded-lg py-1 text-xs transition ${
                      active
                        ? 'bg-white/15 font-semibold text-primary'
                        : 'text-secondary hover:bg-white/6 hover:text-primary'
                    }`}
                  >
                    {lvl.label}
                  </button>
                );
              })}
            </div>
          </div>

          {/* Breadcrumb Trail */}
          {trail.length > 0 && !showSaved && (
            <div className="mt-4 flex flex-wrap items-center gap-1.5 border-t border-white/10 pt-3 text-xs text-secondary">
              <span className="mr-1 font-medium text-primary/70">Path:</span>
              {trail.map((node, idx) => {
                const isLast = idx === trail.length - 1;
                return (
                  <span key={`${node.id}-${idx}`} className="inline-flex items-center gap-1.5">
                    {idx > 0 && <span className="opacity-45">→</span>}
                    <button
                      type="button"
                      onClick={() => handleJumpTrail(node, idx)}
                      className={`rounded-md px-2 py-0.5 transition ${
                        isLast
                          ? 'bg-white/15 font-semibold text-primary'
                          : 'hover:bg-white/10 hover:text-primary'
                      }`}
                    >
                      {node.name}
                    </button>
                  </span>
                );
              })}
            </div>
          )}
        </section>

        {!ready && (
          <div className="rounded-xl border border-white/10 bg-white/[0.03] px-4 py-3 text-sm text-secondary">
            Connecting to YouTube Music…
          </div>
        )}

        {resolveError && (
          <div className="rounded-xl border border-rose-400/30 bg-rose-500/10 px-4 py-3 text-sm text-rose-200">
            {resolveError}
          </div>
        )}

        {/* Saved Crate View */}
        {showSaved ? (
          <section className="space-y-4">
            <div className="flex items-center justify-between">
              <h2 className="type-title-2">Saved Artists</h2>
              <button
                type="button"
                onClick={() => setShowSaved(false)}
                className="text-sm text-secondary hover:text-primary"
              >
                Back to Rabbit Hole
              </button>
            </div>
            {savedArtists.length === 0 ? (
              <div className="rounded-2xl border border-white/10 bg-white/[0.03] p-8 text-center text-sm text-secondary">
                No saved artists yet. Click the heart icon on any discovered artist to save them here.
              </div>
            ) : (
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
                {savedArtists.map((artist) => (
                  <div
                    key={artist.id}
                    className="flex flex-col justify-between rounded-2xl border border-white/10 bg-white/[0.04] p-4"
                  >
                    <div className="flex items-center gap-3.5">
                      <img
                        src={artist.thumbnail ? sizedArtwork(artist.thumbnail, 80) : undefined}
                        alt={artist.name}
                        className="size-16 shrink-0 rounded-xl bg-white/10 object-cover"
                      />
                      <div className="min-w-0 flex-1">
                        <Link
                          to={`/artist/${encodeURIComponent(artist.id)}`}
                          className="block truncate text-sm font-semibold text-primary hover:underline"
                        >
                          {artist.name}
                        </Link>
                        {artist.audienceText && (
                          <p className="mt-0.5 truncate text-xs text-secondary">{artist.audienceText}</p>
                        )}
                      </div>
                    </div>
                    <div className="mt-4 flex items-center gap-2">
                      <button
                        type="button"
                        onClick={() => {
                          didAutoPickRef.current = true;
                          requestSeqRef.current++;
                          setAutoPicking(false);
                          setSearching(false);
                          setResolveError(null);
                          setShowSaved(false);
                          setSeedId(artist.id);
                          setTrail([{ id: artist.id, name: artist.name }]);
                        }}
                        className="inline-flex flex-1 items-center justify-center gap-1.5 rounded-xl bg-white/12 px-3 py-2 text-xs font-semibold text-primary transition hover:bg-white/20"
                      >
                        <ArrowDownRight className="size-3.5" />
                        Start Rabbit Hole
                      </button>
                      <button
                        type="button"
                        onClick={() => handleToggleSave(artist)}
                        title="Remove from Saved"
                        className="inline-flex size-8 items-center justify-center rounded-xl bg-rose-500/20 text-rose-300 transition hover:bg-rose-500/30"
                      >
                        <Heart className="size-4 fill-current" />
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </section>
        ) : hole.isError ? (
          <LoadError error={hole.error} onRetry={() => void hole.refetch()} />
        ) : isLoadingGrid ? (
          <div className="flex flex-col items-center justify-center gap-3 rounded-2xl border border-white/10 bg-white/[0.03] py-16 text-secondary">
            <Loader2 className="size-7 animate-spin text-primary" />
            <p className="text-sm">
              Digging into <span className="font-semibold text-primary">{currentDepthConfig.label}</span>…
            </p>
          </div>
        ) : (
          <>
            {/* Current Seed Banner */}
            {seedArtist && (
              <div className="flex flex-wrap items-center justify-between gap-4 rounded-2xl border border-white/10 bg-white/[0.03] px-4 py-3">
                <div className="flex items-center gap-3">
                  {seedArtist.thumbnail && (
                    <img
                      src={sizedArtwork(seedArtist.thumbnail, 56)}
                      alt={seedArtist.name}
                      className="size-12 rounded-full object-cover"
                    />
                  )}
                  <div>
                    <div className="text-xs tracking-wide text-secondary uppercase">Starting Point</div>
                    <Link
                      to={`/artist/${encodeURIComponent(seedArtist.id)}`}
                      className="text-base font-semibold text-primary hover:underline"
                    >
                      {seedArtist.name}
                    </Link>
                    {seedArtist.audienceText && (
                      <span className="ml-2 text-xs text-secondary">· {seedArtist.audienceText}</span>
                    )}
                  </div>
                </div>
                <div className="text-xs text-secondary">
                  Showing <span className="font-semibold text-primary">{discovered.length}</span> related artists
                </div>
              </div>
            )}

            {/* Discovered Artists Grid */}
            {discovered.length === 0 ? (
              <div className="rounded-2xl border border-white/10 bg-white/[0.03] p-10 text-center text-sm text-secondary">
                No related artists found at this depth. Try another depth level or search a different artist.
              </div>
            ) : (
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
                {discovered.map((artist) => {
                  const isSaved = savedSet.has(artist.id);
                  const isThisPlaying =
                    Boolean(artist.topTrack) &&
                    nowPlaying?.videoId === artist.topTrack?.videoId &&
                    (status === 'playing' || status === 'buffering' || status === 'loading');

                  return (
                    <article
                      key={artist.id}
                      className="group flex flex-col justify-between rounded-2xl border border-white/10 bg-white/[0.04] p-4 transition hover:border-white/20 hover:bg-white/[0.07]"
                    >
                      <div>
                        <div className="relative aspect-square w-full overflow-hidden rounded-xl bg-white/8">
                          {artist.thumbnail ? (
                            <img
                              src={sizedArtwork(artist.thumbnail, 320)}
                              alt={artist.name}
                              loading="lazy"
                              className="size-full object-cover transition duration-300 group-hover:scale-[1.03]"
                            />
                          ) : (
                            <div className="flex size-full items-center justify-center text-secondary">
                              <Compass className="size-10 opacity-40" />
                            </div>
                          )}

                          {artist.viaArtistName && artist.hop > 1 && (
                            <span className="absolute top-2.5 left-2.5 rounded-full bg-black/65 px-2.5 py-0.5 text-[11px] font-medium text-white/90 backdrop-blur-md">
                              via {artist.viaArtistName}
                            </span>
                          )}

                          {artist.topTrack && (
                            <button
                              type="button"
                              onClick={() => handlePreviewTrack(artist)}
                              title={isThisPlaying ? 'Pause preview' : `Play ${artist.topTrack.title}`}
                              className={`absolute right-2.5 bottom-2.5 inline-flex size-10 items-center justify-center rounded-full shadow-lg transition ${
                                isThisPlaying
                                  ? 'bg-white text-black'
                                  : 'bg-black/75 text-white backdrop-blur-md hover:scale-105 hover:bg-white hover:text-black'
                              }`}
                            >
                              {isThisPlaying ? (
                                <Pause className="size-4 fill-current" />
                              ) : (
                                <Play className="size-4 translate-x-0.5 fill-current" />
                              )}
                            </button>
                          )}
                        </div>

                        <div className="mt-3">
                          <Link
                            to={`/artist/${encodeURIComponent(artist.id)}`}
                            className="block truncate text-base font-semibold text-primary hover:underline"
                          >
                            {artist.name}
                          </Link>
                          <p className="mt-0.5 truncate text-xs text-secondary">
                            {artist.audienceText ?? 'YouTube Music artist'}
                          </p>
                          {artist.topTrack && (
                            <p className="mt-1 truncate text-xs text-primary/75">
                              Top: {artist.topTrack.title}
                            </p>
                          )}
                        </div>
                      </div>

                      <div className="mt-4 flex items-center gap-2">
                        <button
                          type="button"
                          onClick={() => handleDiveDeeper(artist)}
                          className="inline-flex flex-1 items-center justify-center gap-1.5 rounded-xl bg-white/12 px-3 py-2 text-xs font-semibold text-primary transition hover:bg-white/20"
                        >
                          <ArrowDownRight className="size-3.5" />
                          Dive deeper
                        </button>
                        <button
                          type="button"
                          onClick={() => handleToggleSave(artist)}
                          title={isSaved ? 'Remove from Saved' : 'Save artist'}
                          className={`inline-flex size-8 items-center justify-center rounded-xl transition ${
                            isSaved
                              ? 'bg-rose-500/20 text-rose-300 hover:bg-rose-500/30'
                              : 'bg-white/8 text-secondary hover:bg-white/15 hover:text-primary'
                          }`}
                        >
                          <Heart className={`size-4 ${isSaved ? 'fill-current' : ''}`} />
                        </button>
                      </div>
                    </article>
                  );
                })}
              </div>
            )}
          </>
        )}
      </div>
    </div>
  );
}
