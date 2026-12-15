package com.music.bitchord.data

import com.music.bitchord.data.model.ArtistPage
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

enum class DepthLevel(
    val label: String,
    val shortDesc: String,
    val hops: Int,
) {
    SURFACE("Surface", "Closest matches & direct peers", 1),
    SHALLOW("Shallow", "1–2 hops from your starting point", 2),
    MID("Mid", "Deeper cuts & adjacent scenes", 2),
    DEEP("Deep", "Underground & lesser-known acts", 3),
    ABYSS("Abyss", "Obscure gems far from the surface", 4),
}

data class RabbitHoleArtist(
    val id: String,
    val name: String,
    val thumbnailUrl: String?,
    val audienceText: String?,
    val audienceCount: Long?,
    val hop: Int,
    val viaArtistName: String?,
    val topTrack: Song?,
    val songs: List<Song> = emptyList(),
)

data class RabbitHoleResult(
    val seed: RabbitHoleArtist,
    val depth: DepthLevel,
    val artists: List<RabbitHoleArtist>,
)

data class SavedRabbitArtist(
    val id: String,
    val name: String,
    val thumbnailUrl: String?,
    val audienceText: String?,
    val savedAt: Long,
)

data class RabbitTrailNode(
    val id: String,
    val name: String,
)

object RabbitHoleRepository {
    private const val MAX_RESULTS = 16
    private val artistCache = ConcurrentHashMap<String, ArtistPage>()

    private val AUDIENCE_REGEX = Regex("""(\d+(?:\.\d+)?)\s*([KMB])?(?=\s|$)""", RegexOption.IGNORE_CASE)

    private val FALLBACK_SEEDS = listOf(
        "Khruangbin",
        "Portishead",
        "Nujabes",
        "Boards of Canada",
        "Men I Trust",
        "BadBadNotGood",
        "Stereolab",
        "Floating Points",
        "Tame Impala",
        "Fela Kuti",
        "Little Dragon",
        "Bonobo",
    )

    fun parseAudienceCount(text: String?): Long? {
        if (text.isNullOrBlank()) return null
        val cleaned = text.replace(",", "")
        val match = AUDIENCE_REGEX.find(cleaned) ?: return null
        val num = match.groupValues[1].toDoubleOrNull() ?: return null
        return when (match.groupValues[2].uppercase()) {
            "B" -> (num * 1_000_000_000L).toLong()
            "M" -> (num * 1_000_000L).toLong()
            "K" -> (num * 1_000L).toLong()
            else -> num.toLong()
        }
    }

    private suspend fun getArtistCached(id: String): ArtistPage? {
        artistCache[id]?.let { return it }
        val page = YtMusicRepository.artistLanding(id).getOrNull() ?: return null
        artistCache.putIfAbsent(id, page)
        return page
    }

    private fun toRabbitArtist(
        id: String,
        page: ArtistPage,
        hop: Int,
        viaArtistName: String?,
    ): RabbitHoleArtist {
        val audienceText = page.monthlyListenerCount ?: page.subscriberCountText
        return RabbitHoleArtist(
            id = id,
            name = page.name ?: page.songs.firstOrNull()?.artist ?: "Unknown Artist",
            thumbnailUrl = page.thumbnailUrl ?: page.songs.firstOrNull()?.thumbnailUrl,
            audienceText = audienceText,
            audienceCount = parseAudienceCount(audienceText),
            hop = hop,
            viaArtistName = viaArtistName,
            topTrack = page.songs.firstOrNull(),
            songs = page.songs.take(5),
        )
    }

    private data class Neighbor(
        val id: String,
        val name: String,
        val thumbnailUrl: String?,
    )

    private fun extractRelatedFromArtistPage(page: ArtistPage, selfId: String): List<Neighbor> {
        val seen = HashSet<String>().apply { add(selfId) }
        val out = ArrayList<Neighbor>()
        for (section in page.sections) {
            val isArtistShelf = section.title.contains("similar", ignoreCase = true) ||
                section.title.contains("fans might", ignoreCase = true) ||
                section.title.contains("related", ignoreCase = true) ||
                (section.items.isNotEmpty() && section.items.all { it.browseId?.startsWith("UC") == true })
            if (!isArtistShelf) continue
            for (item in section.items) {
                val id = item.browseId ?: continue
                if (id.startsWith("UC") && seen.add(id)) {
                    out += Neighbor(id = id, name = item.title, thumbnailUrl = item.thumbnailUrl)
                }
            }
        }
        return out
    }

    private suspend fun getNeighbors(
        selfId: String,
        page: ArtistPage,
        fetchRadio: suspend (String) -> List<Song>,
    ): List<Neighbor> {
        val direct = extractRelatedFromArtistPage(page, selfId).toMutableList()
        if (direct.size >= 4) return direct

        val seedSong = page.songs.firstOrNull() ?: return direct
        val radioSongs = runCatching { fetchRadio(seedSong.videoId) }.getOrDefault(emptyList())
        val seen = direct.mapTo(HashSet()) { it.id }.apply { add(selfId) }
        for (song in radioSongs) {
            val artistId = song.artistId ?: continue
            if (artistId.startsWith("UC") && seen.add(artistId)) {
                direct += Neighbor(
                    id = artistId,
                    name = song.artist,
                    thumbnailUrl = song.thumbnailUrl,
                )
            }
            if (direct.size >= 12) break
        }
        return direct
    }

    private data class DiscoveredNode(
        val id: String,
        val name: String,
        val thumbnailUrl: String?,
        val hop: Int,
        val viaArtistName: String,
    )

    suspend fun digRabbitHole(
        seedArtistId: String,
        depth: DepthLevel,
        fetchArtist: suspend (String) -> ArtistPage? = ::getArtistCached,
        fetchRadio: suspend (String) -> List<Song> = { videoId ->
            YtMusicRepository.radio(videoId).getOrDefault(emptyList())
        },
    ): Result<RabbitHoleResult> = withContext(Dispatchers.IO) {
        runCatching {
            val seedPage = fetchArtist(seedArtistId)
                ?: error("Could not load the starting artist.")
            val seed = toRabbitArtist(seedArtistId, seedPage, hop = 0, viaArtistName = null)
            val visited = HashSet<String>().apply { add(seedArtistId) }
            val pool = ArrayList<DiscoveredNode>()

            val hop1Raw = getNeighbors(seedArtistId, seedPage, fetchRadio)
            val hop1 = ArrayList<DiscoveredNode>()
            for (n in hop1Raw) {
                if (visited.add(n.id)) {
                    val node = DiscoveredNode(n.id, n.name, n.thumbnailUrl, hop = 1, viaArtistName = seed.name)
                    hop1 += node
                    pool += node
                }
            }

            var frontier: List<DiscoveredNode> = hop1
            val semaphore = Semaphore(4)
            for (hop in 2..depth.hops) {
                if (frontier.isEmpty()) break
                val expandCandidates = if (hop >= 3 && frontier.size > 4) {
                    frontier.drop(frontier.size / 3).take(5)
                } else {
                    frontier.take(5)
                }

                val expanded = coroutineScope {
                    expandCandidates.map { node ->
                        async {
                            semaphore.withPermit { node to fetchArtist(node.id) }
                        }
                    }.awaitAll()
                }

                val nextFrontier = ArrayList<DiscoveredNode>()
                for ((node, page) in expanded) {
                    if (page == null) continue
                    val neighbors = getNeighbors(node.id, page, fetchRadio)
                    for (n in neighbors) {
                        if (visited.add(n.id)) {
                            val child = DiscoveredNode(
                                id = n.id,
                                name = n.name,
                                thumbnailUrl = n.thumbnailUrl,
                                hop = hop,
                                viaArtistName = page.name ?: node.name,
                            )
                            nextFrontier += child
                            pool += child
                        }
                    }
                }
                frontier = nextFrontier
            }

            val selectedNodes: List<DiscoveredNode> = when (depth) {
                DepthLevel.SURFACE -> pool.filter { it.hop == 1 }.take(MAX_RESULTS)
                DepthLevel.SHALLOW -> {
                    val h2 = pool.filter { it.hop == 2 }.take(12)
                    val h1Tail = pool.filter { it.hop == 1 }.drop(4)
                    (h2 + h1Tail).take(MAX_RESULTS)
                }
                DepthLevel.MID -> {
                    val h2 = pool.filter { it.hop == 2 }
                    (if (h2.size >= 8) h2 else pool).take(MAX_RESULTS + 6)
                }
                DepthLevel.DEEP -> {
                    val h3 = pool.filter { it.hop >= 3 }
                    val h2 = pool.filter { it.hop == 2 }
                    (h3 + h2).take(MAX_RESULTS + 8)
                }
                DepthLevel.ABYSS -> {
                    val deepest = pool.filter { it.hop >= 3 }.reversed()
                    val mid = pool.filter { it.hop == 2 }.reversed()
                    (deepest + mid + pool).take(MAX_RESULTS + 10)
                }
            }

            val hydrateSem = Semaphore(5)
            val hydrated = coroutineScope {
                selectedNodes.map { node ->
                    async {
                        hydrateSem.withPermit {
                            val page = fetchArtist(node.id)
                            if (page == null) {
                                RabbitHoleArtist(
                                    id = node.id,
                                    name = node.name,
                                    thumbnailUrl = node.thumbnailUrl,
                                    audienceText = null,
                                    audienceCount = null,
                                    hop = node.hop,
                                    viaArtistName = node.viaArtistName,
                                    topTrack = null,
                                )
                            } else {
                                toRabbitArtist(node.id, page, node.hop, node.viaArtistName)
                            }
                        }
                    }
                }.awaitAll()
            }

            val ranked = when (depth) {
                DepthLevel.SURFACE, DepthLevel.SHALLOW -> hydrated.sortedBy { it.hop }
                DepthLevel.MID -> hydrated.sortedBy {
                    kotlin.math.abs((it.audienceCount ?: Long.MAX_VALUE) - 500_000L)
                }
                DepthLevel.DEEP, DepthLevel.ABYSS -> hydrated.sortedWith(
                    compareByDescending<RabbitHoleArtist> { it.hop }
                        .thenBy { it.audienceCount ?: Long.MAX_VALUE },
                )
            }

            RabbitHoleResult(
                seed = seed,
                depth = depth,
                artists = ranked.take(MAX_RESULTS),
            )
        }
    }

    suspend fun resolveSeedArtist(query: String): RabbitHoleArtist? = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext null

        val artistHits = YtMusicRepository.search(trimmed, SearchFilter.ARTISTS).getOrDefault(emptyList())
        val artistId = artistHits.firstNotNullOfOrNull { res ->
            (res as? SearchResult.Browse)?.item?.browseId?.takeIf { it.startsWith("UC") }
        }
            ?: YtMusicRepository.search(trimmed, SearchFilter.ALL).getOrDefault(emptyList())
                .firstNotNullOfOrNull { res ->
                    when (res) {
                        is SearchResult.Browse -> res.item.browseId.takeIf { it.startsWith("UC") }
                        is SearchResult.TopTrack -> res.song.artistId?.takeIf { it.startsWith("UC") }
                        is SearchResult.Track -> res.song.artistId?.takeIf { it.startsWith("UC") }
                    }
                }
            ?: YtMusicRepository.findArtistPageId(trimmed).getOrNull()

        if (artistId.isNullOrBlank()) return@withContext null
        val page = getArtistCached(artistId) ?: return@withContext null
        toRabbitArtist(artistId, page, hop = 0, viaArtistName = null)
    }

    suspend fun searchArtistSuggestions(query: String): List<RabbitHoleArtist> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        val hits = YtMusicRepository.search(trimmed, SearchFilter.ARTISTS).getOrDefault(emptyList())
        hits.mapNotNull { res ->
            val item = (res as? SearchResult.Browse)?.item ?: return@mapNotNull null
            val id = item.browseId.takeIf { it.startsWith("UC") } ?: return@mapNotNull null
            RabbitHoleArtist(
                id = id,
                name = item.title,
                thumbnailUrl = item.thumbnailUrl,
                audienceText = item.subtitle.takeIf { it.isNotBlank() },
                audienceCount = null,
                hop = 0,
                viaArtistName = null,
                topTrack = null,
            )
        }.take(6)
    }

    suspend fun pickRandomSeedArtist(excludeId: String? = null): RabbitHoleArtist? = withContext(Dispatchers.IO) {
        val candidateIds = ArrayList<String>()

        YtMusicRepository.library().getOrNull()?.let { lib ->
            lib.shelves.forEach { shelf ->
                shelf.items.forEach { item ->
                    val id = item.browseId?.takeIf { it.startsWith("UC") && it != excludeId }
                    if (id != null) candidateIds += id
                }
            }
            if (candidateIds.isEmpty()) {
                (lib.likedSongs + lib.librarySongs).forEach { song ->
                    val id = song.artistId?.takeIf { it.startsWith("UC") && it != excludeId }
                    if (id != null) candidateIds += id
                }
            }
        }

        if (candidateIds.isEmpty()) {
            YtMusicRepository.home().getOrNull()?.shelves?.forEach { shelf ->
                shelf.items.forEach { item ->
                    val id = item.browseId?.takeIf { it.startsWith("UC") && it != excludeId }
                    if (id != null) candidateIds += id
                }
            }
        }

        if (candidateIds.isNotEmpty()) {
            val chosen = candidateIds.random()
            val page = getArtistCached(chosen)
            if (page != null) return@withContext toRabbitArtist(chosen, page, hop = 0, viaArtistName = null)
        }

        for (name in FALLBACK_SEEDS.shuffled()) {
            val resolved = resolveSeedArtist(name)
            if (resolved != null && resolved.id != excludeId) return@withContext resolved
        }
        null
    }
}
