package com.music.bitchord.data

import com.music.bitchord.data.model.ArtistPage
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.ShelfLayout
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RabbitHoleRepositoryTest {
    private fun makeArtist(
        id: String,
        name: String,
        audience: String?,
        related: List<Pair<String, String>>,
    ): ArtistPage = ArtistPage(
        songs = listOf(
            Song(
                videoId = "vid-$id",
                title = "$name Hit",
                artist = name,
                artistBrowseId = id,
            ),
        ),
        moreSongsBrowseId = null,
        sections = listOf(
            HomeShelf(
                title = "Fans might also like",
                items = related.map { (rid, rname) ->
                    ShelfItem(
                        title = rname,
                        subtitle = "Artist",
                        thumbnailUrl = null,
                        videoId = null,
                        browseId = rid,
                    )
                },
                layout = ShelfLayout.CIRCLES,
            ),
        ),
        thumbnailUrl = "https://example.com/$id.jpg",
        name = name,
        monthlyListenerCount = audience,
    )

    @Test
    fun parseAudienceCount_handlesUnitsAndPlainNumbers() {
        assertEquals(206_000_000L, RabbitHoleRepository.parseAudienceCount("206M monthly audience"))
        assertEquals(45_200L, RabbitHoleRepository.parseAudienceCount("45.2K subscribers"))
        assertEquals(1_234L, RabbitHoleRepository.parseAudienceCount("1,234 monthly listeners"))
        assertNull(RabbitHoleRepository.parseAudienceCount(null))
    }

    @Test
    fun digRabbitHole_surfaceAndAbyssWalkGraphAndRank() = runBlocking {
        val graph = mapOf(
            "UCseed" to makeArtist("UCseed", "Seed", "10M monthly listeners", listOf("UCmain" to "Main", "UCpeer" to "Peer")),
            "UCmain" to makeArtist("UCmain", "Main", "50M monthly listeners", listOf("UCmid" to "Mid")),
            "UCpeer" to makeArtist("UCpeer", "Peer", "2M monthly listeners", listOf("UCunder" to "Under")),
            "UCmid" to makeArtist("UCmid", "Mid", "400K monthly listeners", listOf("UCabyss" to "AbyssGem")),
            "UCunder" to makeArtist("UCunder", "Under", "80K monthly listeners", listOf("UCabyss" to "AbyssGem")),
            "UCabyss" to makeArtist("UCabyss", "AbyssGem", "5K monthly listeners", emptyList()),
        )

        val surface = RabbitHoleRepository.digRabbitHole(
            seedArtistId = "UCseed",
            depth = DepthLevel.SURFACE,
            fetchArtist = { graph[it] },
            fetchRadio = { emptyList() },
        ).getOrThrow()
        assertEquals(listOf("UCmain", "UCpeer"), surface.artists.map { it.id })

        val abyss = RabbitHoleRepository.digRabbitHole(
            seedArtistId = "UCseed",
            depth = DepthLevel.ABYSS,
            fetchArtist = { graph[it] },
            fetchRadio = { emptyList() },
        ).getOrThrow()
        assertEquals("UCabyss", abyss.artists.first().id)
        assertEquals(3, abyss.artists.first().hop)
    }
}
