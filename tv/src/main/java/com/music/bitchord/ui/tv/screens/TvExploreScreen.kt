package com.music.bitchord.ui.tv.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SubdirectoryArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.session.MediaController
import coil3.compose.AsyncImage
import com.music.bitchord.data.DepthLevel
import com.music.bitchord.data.RabbitHoleArtist
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.playback.playSongs
import com.music.bitchord.ui.MainViewModel
import com.music.bitchord.ui.tv.components.TvChromeScrollEffect
import com.music.bitchord.ui.tv.components.TvErrorState
import com.music.bitchord.ui.tv.theme.TvDimensions
import com.music.bitchord.ui.tv.theme.TvGlass
import com.music.bitchord.ui.tv.theme.TvType
import kotlinx.coroutines.launch

/**
 * Android TV Explore: Rabbit Hole interactive music discovery, D-pad friendly,
 * with Depth selection, Immersion Mix, Radio, and Saved Artists.
 */
@Composable
fun TvExploreScreen(
    viewModel: MainViewModel,
    mediaController: MediaController?,
    onNavigateToDetail: (browseId: String, title: String, subtitle: String, thumbnailUrl: String?, type: BrowseType) -> Unit,
    onNavigateToNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) { viewModel.ensureRabbitHoleLoaded() }

    val state by viewModel.rabbitHole.collectAsState()
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    TvChromeScrollEffect(gridState)

    if (state.showSaved) {
        BackHandler { viewModel.setShowSavedRabbitHole(false) }
    }

    val savedIds = state.savedArtists.mapTo(HashSet()) { it.id }
    val discovered = state.result?.artists.orEmpty()
    val radioSongs = discovered.mapNotNull { it.topTrack }
    val immersionSongs = discovered
        .flatMap { artist -> artist.songs.ifEmpty { listOfNotNull(artist.topTrack) } }
        .distinctBy { it.videoId }
        .shuffled()

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(190.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = TvDimensions.SafeMarginHorizontal,
            end = TvDimensions.SafeMarginHorizontal,
            top = TvDimensions.ContentTop + 3.dp,
            bottom = 42.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White.copy(alpha = 0.08f),
                contentColor = TvGlass.TextPrimary,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedTextField(
                            value = state.query,
                            onValueChange = viewModel::onRabbitHoleQueryChange,
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TvGlass.TextPrimary,
                                unfocusedTextColor = TvGlass.TextPrimary,
                                focusedPlaceholderColor = TvGlass.TextSecondary,
                                unfocusedPlaceholderColor = TvGlass.TextSecondary,
                                focusedLeadingIconColor = TvGlass.TextPrimary,
                                unfocusedLeadingIconColor = TvGlass.TextSecondary,
                            ),
                            placeholder = { Text("Search artist or song...", color = TvGlass.TextSecondary) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { viewModel.searchRabbitHole() }),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { viewModel.searchRabbitHole() },
                            enabled = state.query.isNotBlank(),
                        ) {
                            Icon(Icons.Rounded.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Dig")
                        }
                        OutlinedButton(
                            onClick = viewModel::surpriseMeRabbitHole,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TvGlass.TextPrimary),
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Surprise")
                        }
                        OutlinedButton(
                            onClick = {
                                if (immersionSongs.isNotEmpty()) {
                                    viewModel.setRabbitHoleRadioActive(true)
                                    scope.launch { mediaController?.playSongs(immersionSongs, 0) }
                                    onNavigateToNowPlaying()
                                }
                            },
                            enabled = immersionSongs.isNotEmpty(),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TvGlass.TextPrimary),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Immersion · ${state.depth.label}")
                        }
                        OutlinedButton(
                            onClick = {
                                if (radioSongs.isNotEmpty()) {
                                    viewModel.setRabbitHoleRadioActive(true)
                                    scope.launch { mediaController?.playSongs(radioSongs, 0) }
                                    onNavigateToNowPlaying()
                                }
                            },
                            enabled = radioSongs.isNotEmpty(),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TvGlass.TextPrimary),
                        ) {
                            Icon(Icons.Rounded.Radio, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Radio")
                        }
                        OutlinedButton(
                            onClick = { viewModel.setShowSavedRabbitHole(!state.showSaved) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TvGlass.TextPrimary),
                        ) {
                            Icon(
                                if (state.showSaved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Saved (${state.savedArtists.size})")
                        }
                    }

                    if (state.suggestions.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.suggestions) { artist ->
                                OutlinedButton(
                                    onClick = { viewModel.selectRabbitHoleSuggestion(artist) },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TvGlass.TextPrimary),
                                ) {
                                    Text(artist.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }

                    LazyRow(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            Text(
                                text = "Depth:",
                                style = TvType.Body,
                                color = TvGlass.TextSecondary,
                                modifier = Modifier.padding(end = 4.dp),
                            )
                        }
                        items(DepthLevel.entries) { level ->
                            FilterChip(
                                selected = level == state.depth && !state.showSaved,
                                onClick = { viewModel.setRabbitHoleDepth(level) },
                                colors = FilterChipDefaults.filterChipColors(
                                    labelColor = TvGlass.TextPrimary,
                                    selectedLabelColor = Color.Black,
                                    selectedContainerColor = Color.White,
                                ),
                                label = { Text("${level.label} · ${level.shortDesc}", maxLines = 1) },
                            )
                        }
                    }

                    if (state.trail.isNotEmpty() && !state.showSaved) {
                        LazyRow(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            itemsIndexed(state.trail) { index, node ->
                                if (index > 0) {
                                    Text("→", color = TvGlass.TextSecondary)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.jumpRabbitHoleTrail(index) },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TvGlass.TextPrimary),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(node.name, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.showSaved) {
            if (state.savedArtists.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = "No saved artists yet.",
                        style = TvType.Body,
                        color = TvGlass.TextSecondary,
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            } else {
                items(state.savedArtists, key = { "saved:${it.id}" }) { saved ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        contentColor = TvGlass.TextPrimary,
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            AsyncImage(
                                model = saved.thumbnailUrl,
                                contentDescription = saved.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.06f))
                                    .clickable {
                                        onNavigateToDetail(saved.id, saved.name, "Artist", saved.thumbnailUrl, BrowseType.ARTIST)
                                    },
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = saved.name,
                                color = TvGlass.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.startRabbitHoleFromSaved(saved) },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TvGlass.TextPrimary),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Explore", maxLines = 1)
                                }
                                IconButton(
                                    onClick = {
                                        viewModel.toggleSaveRabbitArtist(saved.id, saved.name, saved.thumbnailUrl, saved.audienceText)
                                    },
                                ) {
                                    Icon(Icons.Rounded.Favorite, contentDescription = "Remove", tint = Color(0xFFFF6B81))
                                }
                            }
                        }
                    }
                }
            }
        } else if (state.error != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                TvErrorState(
                    message = state.error ?: "Error",
                    onRetry = viewModel::retryRabbitHole,
                    modifier = Modifier.padding(top = 36.dp),
                )
            }
        } else if (state.loading) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                ) {
                    CircularProgressIndicator(color = TvGlass.TextPrimary)
                    Text("Digging into ${state.depth.label}…", color = TvGlass.TextSecondary)
                }
            }
        } else {
            items(discovered, key = { it.id }) { artist ->
                TvRabbitArtistCard(
                    artist = artist,
                    isSaved = artist.id in savedIds,
                    onOpenArtist = {
                        onNavigateToDetail(artist.id, artist.name, "Artist", artist.thumbnailUrl, BrowseType.ARTIST)
                    },
                    onPlayPreview = {
                        val track = artist.topTrack ?: return@TvRabbitArtistCard
                        scope.launch { mediaController?.playSongs(listOf(track), 0) }
                        onNavigateToNowPlaying()
                    },
                    onDive = { viewModel.diveDeeperRabbitHole(artist) },
                    onToggleSave = {
                        viewModel.toggleSaveRabbitArtist(artist.id, artist.name, artist.thumbnailUrl, artist.audienceText)
                    },
                )
            }
        }
    }
}

@Composable
private fun TvRabbitArtistCard(
    artist: RabbitHoleArtist,
    isSaved: Boolean,
    onOpenArtist: () -> Unit,
    onPlayPreview: () -> Unit,
    onDive: () -> Unit,
    onToggleSave: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.08f),
        contentColor = TvGlass.TextPrimary,
        modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp)),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .clickable(onClick = onOpenArtist),
            ) {
                AsyncImage(
                    model = artist.thumbnailUrl,
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (!artist.viaArtistName.isNullOrBlank() && artist.hop > 1) {
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                    ) {
                        Text(
                            text = "via ${artist.viaArtistName}",
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                if (artist.topTrack != null) {
                    IconButton(
                        onClick = onPlayPreview,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.78f)),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = Color.White)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = artist.name,
                color = TvGlass.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = artist.audienceText ?: "YouTube Music artist",
                color = TvGlass.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(
                    onClick = onDive,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TvGlass.TextPrimary),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Icon(Icons.Rounded.SubdirectoryArrowRight, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Dive", maxLines = 1)
                }
                IconButton(onClick = onToggleSave) {
                    Icon(
                        imageVector = if (isSaved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Save",
                        tint = if (isSaved) Color(0xFFFF6B81) else TvGlass.TextSecondary,
                    )
                }
            }
        }
    }
}
