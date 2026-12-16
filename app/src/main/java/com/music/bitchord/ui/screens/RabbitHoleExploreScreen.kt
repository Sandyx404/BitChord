package com.music.bitchord.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SubdirectoryArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.data.DepthLevel
import com.music.bitchord.data.RabbitHoleArtist
import com.music.bitchord.data.SavedRabbitArtist
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.MainViewModel
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PAGE_GUTTER
import kotlin.math.roundToInt

@Composable
fun RabbitHoleExploreScreen(
    state: MainViewModel.RabbitHoleUiState,
    listState: LazyListState,
    currentPlayingVideoId: String?,
    isPlaying: Boolean,
    onEnsureLoaded: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSelectSuggestion: (RabbitHoleArtist) -> Unit,
    onSurpriseMe: () -> Unit,
    onDepthChange: (DepthLevel) -> Unit,
    onDiveDeeper: (RabbitHoleArtist) -> Unit,
    onJumpTrail: (Int) -> Unit,
    onOpenArtist: (id: String, name: String, thumbnailUrl: String?) -> Unit,
    onPreviewTrack: (RabbitHoleArtist) -> Unit,
    onPlayRadio: (List<Song>, String) -> Unit,
    onToggleSave: (id: String, name: String, thumbnailUrl: String?, audienceText: String?) -> Unit,
    onToggleShowSaved: (Boolean) -> Unit,
    onStartFromSaved: (SavedRabbitArtist) -> Unit,
    onRetry: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) {
        onEnsureLoaded()
    }

    val savedIds = state.savedArtists.mapTo(HashSet()) { it.id }
    val discovered = state.result?.artists.orEmpty()
    val radioSongs = discovered.mapNotNull { it.topTrack }
    val immersionSongs = discovered
        .flatMap { artist -> artist.songs.ifEmpty { listOfNotNull(artist.topTrack) } }
        .distinctBy { it.videoId }
        .shuffled()

    val primaryText = MaterialTheme.colorScheme.onSurface
    val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant
    val cardSurface = MaterialTheme.colorScheme.surfaceContainerHigh
    val outlineButtonColors = ButtonDefaults.outlinedButtonColors(contentColor = primaryText)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columns = when {
            maxWidth >= 900.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }

        LazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Text(
                    text = "Explore",
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(
                        start = PAGE_GUTTER,
                        end = PAGE_GUTTER,
                        top = 8.dp,
                        bottom = 12.dp,
                    ),
                )
            }

            // Control card: Search, Suggestions, Depth Slider, Radio, Immersion & Saved
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = cardSurface,
                    contentColor = primaryText,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PAGE_GUTTER),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            OutlinedTextField(
                                value = state.query,
                                onValueChange = onQueryChange,
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = primaryText,
                                    unfocusedTextColor = primaryText,
                                    focusedPlaceholderColor = secondaryText,
                                    unfocusedPlaceholderColor = secondaryText,
                                    focusedLeadingIconColor = primaryText,
                                    unfocusedLeadingIconColor = secondaryText,
                                ),
                                placeholder = {
                                    Text(
                                        "Artist or song...",
                                        color = secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Search, contentDescription = null)
                                },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = onSearch,
                                enabled = state.query.isNotBlank(),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Rounded.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Dig")
                            }
                        }

                        if (state.suggestions.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = primaryText,
                                tonalElevation = 4.dp,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                    state.suggestions.forEach { artist ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onSelectSuggestion(artist) }
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                        ) {
                                            AsyncImage(
                                                model = artist.thumbnailUrl,
                                                contentDescription = artist.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = artist.name,
                                                    color = primaryText,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (!artist.audienceText.isNullOrBlank()) {
                                                    Text(
                                                        text = artist.audienceText.orEmpty(),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = secondaryText,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            OutlinedButton(
                                onClick = onSurpriseMe,
                                colors = outlineButtonColors,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            ) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Surprise", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = {
                                    val title = "Rabbit Hole · ${state.result?.seed?.name ?: "Explore"} (${state.depth.label})"
                                    onPlayRadio(radioSongs, title)
                                },
                                enabled = radioSongs.isNotEmpty(),
                                colors = outlineButtonColors,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            ) {
                                Icon(Icons.Rounded.Radio, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (state.radioActive) "Radio On" else "Radio",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(
                                onClick = { onToggleShowSaved(!state.showSaved) },
                                colors = outlineButtonColors,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            ) {
                                Icon(
                                    if (state.showSaved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Saved (${state.savedArtists.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        // Immersion Mode button: random mix across discovered artists, named after the depth level
                        Button(
                            onClick = {
                                val seedName = state.result?.seed?.name ?: "Explore"
                                val title = "${state.depth.label} Immersion · $seedName"
                                onPlayRadio(immersionSongs, title)
                            },
                            enabled = immersionSongs.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Immersion Mix · ${state.depth.label}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        // Depth Slider
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Depth: ${state.depth.label}",
                                    color = primaryText,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = state.depth.shortDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Slider(
                                value = state.depth.ordinal.toFloat(),
                                onValueChange = { raw ->
                                    val idx = raw.roundToInt().coerceIn(0, DepthLevel.entries.lastIndex)
                                    onDepthChange(DepthLevel.entries[idx])
                                },
                                valueRange = 0f..DepthLevel.entries.lastIndex.toFloat(),
                                steps = DepthLevel.entries.size - 2,
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(DepthLevel.entries) { level ->
                                    FilterChip(
                                        selected = level == state.depth && !state.showSaved,
                                        onClick = { onDepthChange(level) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            labelColor = primaryText,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                        label = { Text(level.label, style = MaterialTheme.typography.labelSmall) },
                                    )
                                }
                            }
                        }

                        // Breadcrumb trail
                        if (state.trail.isNotEmpty() && !state.showSaved) {
                            LazyRow(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                itemsIndexed(state.trail) { index, node ->
                                    if (index > 0) {
                                        Text(
                                            text = "→",
                                            color = secondaryText,
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                    val isLast = index == state.trail.lastIndex
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isLast) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            Color.Transparent
                                        },
                                        modifier = Modifier.clickable { onJumpTrail(index) },
                                    ) {
                                        Text(
                                            text = node.name,
                                            color = if (isLast) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                primaryText
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }

            if (state.showSaved) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PAGE_GUTTER, vertical = 4.dp),
                    ) {
                        Text(
                            "Saved Artists",
                            color = MaterialTheme.colorScheme.onBackground,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        TextButton(onClick = { onToggleShowSaved(false) }) {
                            Text("Back")
                        }
                    }
                }
                if (state.savedArtists.isEmpty()) {
                    item {
                        MessageState("No saved artists yet. Tap the heart on any artist to save them here.")
                    }
                } else {
                    val rows = state.savedArtists.chunked(columns)
                    items(rows) { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
                        ) {
                            row.forEach { saved ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = cardSurface,
                                    contentColor = primaryText,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            AsyncImage(
                                                model = saved.thumbnailUrl,
                                                contentDescription = saved.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = saved.name,
                                                    color = primaryText,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.clickable {
                                                        onOpenArtist(saved.id, saved.name, saved.thumbnailUrl)
                                                    },
                                                )
                                                if (!saved.audienceText.isNullOrBlank()) {
                                                    Text(
                                                        text = saved.audienceText.orEmpty(),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = secondaryText,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            OutlinedButton(
                                                onClick = { onStartFromSaved(saved) },
                                                colors = outlineButtonColors,
                                                modifier = Modifier.weight(1f),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            ) {
                                                Text("Explore", style = MaterialTheme.typography.labelMedium)
                                            }
                                            IconButton(
                                                onClick = {
                                                    onToggleSave(saved.id, saved.name, saved.thumbnailUrl, saved.audienceText)
                                                },
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Favorite,
                                                    contentDescription = "Remove from Saved",
                                                    tint = MaterialTheme.colorScheme.error,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            repeat(columns - row.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else if (state.error != null) {
                item {
                    MessageState(state.error, actionLabel = "Retry", onAction = onRetry)
                }
            } else if (state.loading) {
                item {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "Digging into ${state.depth.label}…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
            } else {
                state.result?.seed?.let { seed ->
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = cardSurface,
                            contentColor = primaryText,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PAGE_GUTTER)
                                .padding(bottom = 10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .clickable { onOpenArtist(seed.id, seed.name, seed.thumbnailUrl) }
                                    .padding(12.dp),
                            ) {
                                AsyncImage(
                                    model = seed.thumbnailUrl,
                                    contentDescription = seed.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "STARTING POINT",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = secondaryText,
                                    )
                                    Text(
                                        text = seed.name,
                                        color = primaryText,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "${discovered.size} artists",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = secondaryText,
                                )
                            }
                        }
                    }
                }

                if (discovered.isEmpty() && state.result != null) {
                    item {
                        MessageState("No related artists found at this depth. Try another depth or artist.")
                    }
                } else {
                    val rows = discovered.chunked(columns)
                    items(rows) { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
                        ) {
                            row.forEach { artist ->
                                val isSaved = artist.id in savedIds
                                val isThisPlaying = artist.topTrack != null &&
                                    currentPlayingVideoId == artist.topTrack?.videoId &&
                                    isPlaying
                                RabbitHoleArtistCard(
                                    artist = artist,
                                    isSaved = isSaved,
                                    isPlaying = isThisPlaying,
                                    onOpenArtist = { onOpenArtist(artist.id, artist.name, artist.thumbnailUrl) },
                                    onPreviewTrack = { onPreviewTrack(artist) },
                                    onDiveDeeper = { onDiveDeeper(artist) },
                                    onToggleSave = {
                                        onToggleSave(artist.id, artist.name, artist.thumbnailUrl, artist.audienceText)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(columns - row.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RabbitHoleArtistCard(
    artist: RabbitHoleArtist,
    isSaved: Boolean,
    isPlaying: Boolean,
    onOpenArtist: () -> Unit,
    onPreviewTrack: () -> Unit,
    onDiveDeeper: () -> Unit,
    onToggleSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primaryText = MaterialTheme.colorScheme.onSurface
    val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = primaryText,
        modifier = modifier.border(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
            shape = RoundedCornerShape(16.dp),
        ),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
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
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }

                if (artist.topTrack != null) {
                    Surface(
                        shape = CircleShape,
                        color = if (isPlaying) Color.White else Color.Black.copy(alpha = 0.75f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .size(38.dp)
                            .clickable(onClick = onPreviewTrack),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Preview",
                                tint = if (isPlaying) Color.Black else Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = artist.name,
                color = primaryText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClick = onOpenArtist),
            )
            Text(
                text = artist.audienceText ?: "YouTube Music artist",
                style = MaterialTheme.typography.bodySmall,
                color = secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            artist.topTrack?.let { track ->
                Text(
                    text = "Top: ${track.title}",
                    style = MaterialTheme.typography.labelSmall,
                    color = primaryText.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                    onClick = onDiveDeeper,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = primaryText),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Icon(Icons.Rounded.SubdirectoryArrowRight, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Dive", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                IconButton(
                    onClick = onToggleSave,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = if (isSaved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isSaved) "Remove from Saved" else "Save artist",
                        tint = if (isSaved) MaterialTheme.colorScheme.error else secondaryText,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun DigInTheHoleDialog(
    seedArtistName: String,
    onDismiss: () -> Unit,
    onSelectDepth: (DepthLevel) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Dig in the hole",
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Choose depth from $seedArtistName to queue random songs next:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DepthLevel.entries.forEach { level ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectDepth(level) },
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Text(
                                text = level.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = level.shortDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
fun RabbitHoleExploreTab(
    viewModel: MainViewModel,
    listState: LazyListState,
    currentPlayingVideoId: String?,
    isPlaying: Boolean,
    onPlayPauseToggle: () -> Unit,
    onPlayPreviewTrack: (com.music.bitchord.data.RabbitHoleArtist, Song) -> Unit,
    onPlayRadioSongs: (List<Song>, String) -> Unit,
    contentPadding: PaddingValues,
) {
    val state by viewModel.rabbitHole.collectAsStateWithLifecycle()
    RabbitHoleExploreScreen(
        state = state,
        listState = listState,
        currentPlayingVideoId = currentPlayingVideoId,
        isPlaying = isPlaying,
        onEnsureLoaded = viewModel::ensureRabbitHoleLoaded,
        onQueryChange = viewModel::onRabbitHoleQueryChange,
        onSearch = { viewModel.searchRabbitHole() },
        onSelectSuggestion = viewModel::selectRabbitHoleSuggestion,
        onSurpriseMe = viewModel::surpriseMeRabbitHole,
        onDepthChange = viewModel::setRabbitHoleDepth,
        onDiveDeeper = viewModel::diveDeeperRabbitHole,
        onJumpTrail = viewModel::jumpRabbitHoleTrail,
        onOpenArtist = { id, name, thumb ->
            viewModel.openDetail(
                browseId = id,
                title = name,
                subtitle = "Artist",
                thumbnailUrl = thumb,
            )
        },
        onPreviewTrack = { artist ->
            val track = artist.topTrack ?: return@RabbitHoleExploreScreen
            if (currentPlayingVideoId == track.videoId) {
                onPlayPauseToggle()
            } else {
                viewModel.setRabbitHoleRadioActive(false)
                onPlayPreviewTrack(artist, track)
            }
        },
        onPlayRadio = { songs, title ->
            if (songs.isNotEmpty()) {
                viewModel.setRabbitHoleRadioActive(true)
                onPlayRadioSongs(songs, title)
            }
        },
        onToggleSave = viewModel::toggleSaveRabbitArtist,
        onToggleShowSaved = viewModel::setShowSavedRabbitHole,
        onStartFromSaved = viewModel::startRabbitHoleFromSaved,
        onRetry = viewModel::retryRabbitHole,
        contentPadding = contentPadding,
    )
}
