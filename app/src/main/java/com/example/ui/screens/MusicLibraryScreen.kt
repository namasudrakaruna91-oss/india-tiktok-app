package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.FirebaseStorageHelper
import com.example.data.MusicSearchUiState
import com.example.data.MusicTrackRecord
import com.example.data.OnlineMusicSearchCoordinator
import com.example.ui.components.IndiaTikTokLogo
import com.example.ui.components.IndiaTikTokLogoHeader
import com.example.ui.components.IndiaTikTokLogoSize
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.CrimsonSoft
import com.example.ui.theme.NoirBackground
import com.example.ui.theme.NoirBorder
import com.example.ui.theme.NoirSurface
import com.example.ui.theme.NoirSurfaceElevated
import com.example.ui.theme.NoirTextMuted
import com.example.ui.theme.NoirTextPrimary
import com.example.ui.theme.NoirTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.util.AppSafetyAndLanguageHelper
import com.example.ui.util.MusicClipHelper
import com.example.ui.util.MusicPlaybackState
import com.example.ui.util.MusicPreviewPlayer
import com.example.ui.util.formatDurationMs
import com.example.ui.util.formatDurationSeconds
import com.example.ui.viewmodel.AppViewModel

/**
 * Pure filter helper so Music Library search/language/category logic can be unit tested cleanly.
 * Supports all 41 documented languages, Romanized aliases, partial/typo matching, and explicit-content blocking.
 */
fun filterMusicTracks(
    tracks: List<MusicTrackRecord>,
    query: String,
    languageCode: String,
    category: String,
): List<MusicTrackRecord> {
    if (AppSafetyAndLanguageHelper.isExplicitSexualQuery(query)) return emptyList()
    val tokens = AppSafetyAndLanguageHelper.foldText(query)
        .split(' ')
        .filter { it.isNotEmpty() }
    return tracks.filter { track ->
        if (AppSafetyAndLanguageHelper.isExplicitSexualText(track.title) ||
            AppSafetyAndLanguageHelper.isExplicitSexualText(track.singer)
        ) return@filter false
        val matchesLang = AppSafetyAndLanguageHelper.matchesLanguageFilter(
            languageCode = track.languageCode,
            languageName = track.languageName,
            filterCode = languageCode,
        )
        val matchesCategory = category == "All" ||
            track.category.equals(category, ignoreCase = true)
        val hay = AppSafetyAndLanguageHelper.musicTrackSearchBlob(track)
        val matchesQuery = tokens.isEmpty() || tokens.all { AppSafetyAndLanguageHelper.haystackMatchesToken(hay, it) }
        matchesLang && matchesCategory && matchesQuery
    }
}

@Composable
fun MusicLibraryScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onUseTrack: (MusicTrackRecord) -> Unit,
    onOpenOwnerMusic: (() -> Unit)? = null,
    initialQuery: String = "",
    pickerMode: Boolean = false,
) {
    val searchState by vm.onlineMusicSearchState.collectAsState()
    val ownerConfig by vm.ownerControlConfig.collectAsState()
    val selectedForUpload by vm.selectedMusicForUpload.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember(context) { MusicPreviewPlayer(context.applicationContext, scope) }
    val playback by player.state.collectAsState()

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var pendingClipTrack by remember { mutableStateOf<MusicTrackRecord?>(null) }

    BackHandler(enabled = pendingClipTrack != null) {
        player.stop()
        pendingClipTrack = null
    }

    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank()) {
            vm.searchOnlineMusic(initialQuery, immediate = true)
        } else {
            vm.loadDefaultTrendingMusic()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirBackground),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Header bar with Back arrow + official KABRAZO logo
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 988.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(
                onClick = {
                    player.stop()
                    if (pendingClipTrack != null) {
                        pendingClipTrack = null
                    } else {
                        onBack()
                    }
                },
                modifier = Modifier.testTag("music_library_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = if (pendingClipTrack != null) "Back to song list" else "Back from Music Search",
                    tint = NoirTextPrimary,
                )
            }
            IndiaTikTokLogoHeader(
                title = when {
                    pendingClipTrack != null -> "Select Song Clip"
                    pickerMode -> "Search Online Song"
                    else -> "Online Music Search"
                },
                subtitle = if (pendingClipTrack != null) {
                    "Pick 15s, 30s, 60s, or 120s and slide to choose clip"
                } else {
                    "iTunes + Audius · Tap any song to select clip"
                },
                logoSize = IndiaTikTokLogoSize.SMALL,
                modifier = Modifier.weight(1f),
            )
        }

        if (!ownerConfig.musicLibraryEnabled && !vm.isVerifiedOwner) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, NoirBorder),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp).testTag("music_library_paused_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.LibraryMusic, contentDescription = "Music Library paused", tint = NoirTextMuted, modifier = Modifier.size(36.dp))
                        Text("Music Search is currently OFF", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                        Text("The Owner has temporarily paused music search. Existing videos are safely preserved.", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    }
                }
            }
        } else {
            val clipTrack = pendingClipTrack
            if (clipTrack != null) {
                SongClipSelectorContent(
                    track = clipTrack,
                    player = player,
                    playback = playback,
                    onBack = {
                        player.stop()
                        pendingClipTrack = null
                    },
                    onConfirmClip = { clippedTrack ->
                        player.stop()
                        pendingClipTrack = null
                        onUseTrack(clippedTrack)
                    },
                    modifier = Modifier.weight(1f).widthIn(max = 640.dp),
                )
            } else {
                OnlineMusicSearchContent(
                    searchState = searchState,
                    query = query,
                    onQueryChange = { next ->
                        query = next
                        player.stop()
                        vm.searchOnlineMusic(next)
                    },
                    onQuickLanguage = { langCode, langName, _ ->
                        query = langName
                        player.stop()
                        vm.searchOnlineMusic(
                            rawQuery = "",
                            immediate = true,
                            languageCode = langCode,
                            languageName = langName,
                            useLanguageFallbacks = true,
                        )
                    },
                    onRetry = {
                        player.stop()
                        val matchedChip = OnlineMusicSearchCoordinator.findLanguageChip("", query)
                        if (query.isBlank()) {
                            vm.loadDefaultTrendingMusic(force = true)
                        } else if (matchedChip != null) {
                            vm.searchOnlineMusic(
                                rawQuery = "",
                                immediate = true,
                                languageCode = matchedChip.code,
                                languageName = matchedChip.label,
                                useLanguageFallbacks = true,
                            )
                        } else {
                            vm.searchOnlineMusic(query, immediate = true)
                        }
                    },
                    onClear = {
                        query = ""
                        player.stop()
                        vm.clearOnlineMusicSearch()
                    },
                    playback = playback,
                    selectedTrackId = selectedForUpload?.id.orEmpty(),
                    isVerifiedOwner = vm.isVerifiedOwner,
                    onTogglePlay = { track ->
                        val clipDurSec = MusicClipHelper.effectiveClipDurationSec(track)
                        player.togglePlayPause(
                            trackId = track.id,
                            audioUrl = track.audioUrl,
                            fallbackDurationSec = track.durationSec,
                            clipStartMs = track.clipStartSec.coerceAtLeast(0L) * 1000L,
                            clipDurationMs = clipDurSec * 1000L,
                        )
                    },
                    onSeek = { player.seekTo(it) },
                    onUseTrack = { track ->
                        player.stop()
                        pendingClipTrack = track
                    },
                    onOpenOwnerMusic = onOpenOwnerMusic?.let { action ->
                        {
                            player.stop()
                            action()
                        }
                    },
                    modifier = Modifier.weight(1f).widthIn(max = 988.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicPickerSheet(
    vm: AppViewModel,
    onDismiss: () -> Unit,
    onSelectTrack: (MusicTrackRecord) -> Unit,
) {
    val searchState by vm.onlineMusicSearchState.collectAsState()
    val selectedForUpload by vm.selectedMusicForUpload.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember(context) { MusicPreviewPlayer(context.applicationContext, scope) }
    val playback by player.state.collectAsState()

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    var query by remember { mutableStateOf("") }
    var pendingClipTrack by remember { mutableStateOf<MusicTrackRecord?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    BackHandler(enabled = pendingClipTrack != null) {
        player.stop()
        pendingClipTrack = null
    }

    LaunchedEffect(Unit) {
        vm.loadDefaultTrendingMusic()
    }

    ModalBottomSheet(
        onDismissRequest = {
            player.stop()
            pendingClipTrack = null
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = NoirSurface,
        contentColor = NoirTextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 360.dp, max = 660.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    if (pendingClipTrack != null) {
                        IconButton(
                            onClick = {
                                player.stop()
                                pendingClipTrack = null
                            },
                            modifier = Modifier.testTag("music_picker_clip_back_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to song list", tint = NoirTextPrimary)
                        }
                    } else {
                        IndiaTikTokLogo(size = IndiaTikTokLogoSize.SMALL, showBorder = true)
                    }
                    Column {
                        Text(
                            if (pendingClipTrack != null) "Select Song Clip" else "Pick Music Online",
                            style = MaterialTheme.typography.titleMedium,
                            color = NoirTextPrimary,
                        )
                        Text(
                            if (pendingClipTrack != null) {
                                "Pick 15s, 30s, 60s, or 120s and slide to choose clip"
                            } else {
                                "iTunes + Audius live previews · Attach clip to your video"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirTextSecondary,
                        )
                    }
                }
                IconButton(onClick = { player.stop(); pendingClipTrack = null; onDismiss() }) {
                    Icon(Icons.Filled.Close, contentDescription = "Close music picker", tint = NoirTextSecondary)
                }
            }
            val clipTrack = pendingClipTrack
            if (clipTrack != null) {
                SongClipSelectorContent(
                    track = clipTrack,
                    player = player,
                    playback = playback,
                    onBack = {
                        player.stop()
                        pendingClipTrack = null
                    },
                    onConfirmClip = { clippedTrack ->
                        player.stop()
                        pendingClipTrack = null
                        onSelectTrack(clippedTrack)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                )
            } else {
                OnlineMusicSearchContent(
                    searchState = searchState,
                    query = query,
                    onQueryChange = { next ->
                        query = next
                        player.stop()
                        vm.searchOnlineMusic(next)
                    },
                    onQuickLanguage = { langCode, langName, _ ->
                        query = langName
                        player.stop()
                        vm.searchOnlineMusic(
                            rawQuery = "",
                            immediate = true,
                            languageCode = langCode,
                            languageName = langName,
                            useLanguageFallbacks = true,
                        )
                    },
                    onRetry = {
                        player.stop()
                        val matchedChip = OnlineMusicSearchCoordinator.findLanguageChip("", query)
                        if (query.isBlank()) {
                            vm.loadDefaultTrendingMusic(force = true)
                        } else if (matchedChip != null) {
                            vm.searchOnlineMusic(
                                rawQuery = "",
                                immediate = true,
                                languageCode = matchedChip.code,
                                languageName = matchedChip.label,
                                useLanguageFallbacks = true,
                            )
                        } else {
                            vm.searchOnlineMusic(query, immediate = true)
                        }
                    },
                    onClear = {
                        query = ""
                        player.stop()
                        vm.clearOnlineMusicSearch()
                    },
                    playback = playback,
                    selectedTrackId = selectedForUpload?.id.orEmpty(),
                    isVerifiedOwner = vm.isVerifiedOwner,
                    onTogglePlay = { track ->
                        val clipDurSec = MusicClipHelper.effectiveClipDurationSec(track)
                        player.togglePlayPause(
                            trackId = track.id,
                            audioUrl = track.audioUrl,
                            fallbackDurationSec = track.durationSec,
                            clipStartMs = track.clipStartSec.coerceAtLeast(0L) * 1000L,
                            clipDurationMs = clipDurSec * 1000L,
                        )
                    },
                    onSeek = { player.seekTo(it) },
                    onUseTrack = { track ->
                        player.stop()
                        pendingClipTrack = track
                    },
                    onOpenOwnerMusic = null,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun OnlineMusicSearchContent(
    searchState: MusicSearchUiState,
    query: String,
    onQueryChange: (String) -> Unit,
    onQuickLanguage: (String, String, String) -> Unit,
    onRetry: () -> Unit,
    onClear: () -> Unit,
    playback: MusicPlaybackState,
    selectedTrackId: String,
    isVerifiedOwner: Boolean,
    onTogglePlay: (MusicTrackRecord) -> Unit,
    onSeek: (Long) -> Unit,
    onUseTrack: (MusicTrackRecord) -> Unit,
    onOpenOwnerMusic: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NoirInputField(
                value = query,
                onValueChange = onQueryChange,
                placeholderText = "Search any song or artist online (e.g. Bollywood, Zubeen Garg, Bengali)",
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search music online", tint = NoirTextSecondary) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = onClear,
                            modifier = Modifier.testTag("music_search_clear_button"),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear music search", tint = NoirTextSecondary)
                        }
                    }
                } else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("music_search_input"),
            )
        }

        // Quick language category chips (trigger real iTunes + Audius online search, never offline list)
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(OnlineMusicSearchCoordinator.languageChips, key = { it.code }) { chip ->
                    MusicFilterChip(
                        label = chip.label,
                        selected = query.equals(chip.searchQuery, ignoreCase = true) ||
                            query.equals(chip.label, ignoreCase = true),
                        testTag = "music_quick_${chip.label.lowercase()}",
                    ) {
                        onQuickLanguage(chip.code, chip.label, chip.searchQuery)
                    }
                }
            }
        }

        if (isVerifiedOwner && onOpenOwnerMusic != null) {
            item {
                OutlinedButton(
                    onClick = onOpenOwnerMusic,
                    border = BorderStroke(1.dp, CrimsonPrimary),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("music_open_owner_manage_button"),
                ) {
                    Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Manage Music Library (Owner Only)", color = CrimsonPrimary)
                }
            }
        }

        when (searchState) {
            is MusicSearchUiState.Idle -> {
                item {
                    Surface(
                        color = NoirSurfaceElevated,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, NoirBorder),
                        modifier = Modifier.fillMaxWidth().testTag("music_idle_prompt_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(34.dp))
                            Text("Search Music Online", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                            Text(
                                "Type any song title, singer, or tap a language chip to search online via iTunes and Audius. No offline song list is used.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirTextSecondary,
                            )
                        }
                    }
                }
            }

            is MusicSearchUiState.Loading -> {
                item {
                    Surface(
                        color = NoirSurfaceElevated,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, NoirBorder),
                        modifier = Modifier.fillMaxWidth().testTag("music_loading_indicator"),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            LinearProgressIndicator(
                                color = CrimsonPrimary,
                                trackColor = NoirBackground,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                "Searching iTunes & Audius online for \"${searchState.query}\"…",
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirTextSecondary,
                            )
                        }
                    }
                }
            }

            is MusicSearchUiState.Error -> {
                item {
                    Surface(
                        color = CrimsonSoft,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, CrimsonPrimary),
                        modifier = Modifier.fillMaxWidth().testTag("music_network_error_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                "Online Music Search Error",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = CrimsonPrimary,
                            )
                            Text(
                                searchState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirTextPrimary,
                            )
                            OutlinedButton(
                                onClick = onRetry,
                                border = BorderStroke(1.dp, CrimsonPrimary),
                                modifier = Modifier.height(48.dp).testTag("music_retry_button"),
                            ) {
                                Text("Retry Search", color = CrimsonPrimary)
                            }
                        }
                    }
                }
            }

            is MusicSearchUiState.Empty -> {
                item {
                    Surface(
                        color = NoirSurfaceElevated,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, NoirBorder),
                        modifier = Modifier.fillMaxWidth().testTag("music_empty_state_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            IndiaTikTokLogo(size = IndiaTikTokLogoSize.SMALL, showBorder = true)
                            Icon(
                                imageVector = Icons.Filled.LibraryMusic,
                                contentDescription = "No results",
                                tint = CrimsonPrimary,
                                modifier = Modifier.size(38.dp),
                            )
                            Text(
                                text = "No results",
                                style = MaterialTheme.typography.titleLarge,
                                color = NoirTextPrimary,
                            )
                            Text(
                                text = "No matching songs were returned by iTunes or Audius for \"${searchState.query}\". Try another song name, artist, or language.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirTextSecondary,
                            )
                            OutlinedButton(
                                onClick = onClear,
                                border = BorderStroke(1.dp, CrimsonPrimary),
                                modifier = Modifier.height(48.dp),
                            ) {
                                Text("Clear Search", color = CrimsonPrimary)
                            }
                        }
                    }
                }
            }

            is MusicSearchUiState.Success -> {
                val uniqueTracks = searchState.tracks.distinctBy { it.id }
                item {
                    Text(
                        "${uniqueTracks.size} online song${if (uniqueTracks.size == 1) "" else "s"} for \"${searchState.query}\"",
                        style = MaterialTheme.typography.labelLarge,
                        color = NoirTextSecondary,
                    )
                }
                items(uniqueTracks, key = { it.id }) { track ->
                    MusicTrackCard(
                        track = track,
                        playback = playback,
                        isSelected = track.id == selectedTrackId,
                        onTogglePlay = { onTogglePlay(track) },
                        onSeek = onSeek,
                        onUseTrack = { onUseTrack(track) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MusicFilterChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = if (selected) CrimsonPrimary else NoirSurfaceElevated,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, if (selected) CrimsonPrimary else NoirBorder),
        modifier = Modifier.height(48.dp).testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) NoirTextPrimary else NoirTextSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun MusicTrackCard(
    track: MusicTrackRecord,
    playback: MusicPlaybackState,
    isSelected: Boolean,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onUseTrack: () -> Unit,
) {
    val isActive = playback.activeTrackId == track.id
    val isPlaying = isActive && playback.isPlaying
    val isBuffering = isActive && playback.isBuffering
    val clipDurationSec = MusicClipHelper.effectiveClipDurationSec(track)
    val clipDurationMs = clipDurationSec * 1000L
    val clipStartMs = if (isActive) playback.clipStartMs else (track.clipStartSec.coerceAtLeast(0L) * 1000L)
    val totalMs = if (isActive && playback.clipEndMs > playback.clipStartMs) {
        (playback.clipEndMs - playback.clipStartMs)
    } else {
        clipDurationMs
    }
    val currentMs = if (isActive) (playback.positionMs - clipStartMs).coerceIn(0L, maxOf(totalMs, 1L)) else 0L

    Surface(
        onClick = onUseTrack,
        color = NoirSurfaceElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (isSelected || isPlaying) CrimsonPrimary else NoirBorder),
        modifier = Modifier.fillMaxWidth().testTag("music_track_card_${track.id}"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Cover art thumbnail
                Surface(
                    color = CrimsonSoft,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.size(58.dp),
                ) {
                    if (track.coverUrl.isNotBlank() &&
                        (FirebaseStorageHelper.isRemoteHttpsUrl(track.coverUrl) || FirebaseStorageHelper.isLocalUploadableUri(track.coverUrl))
                    ) {
                        AsyncImage(
                            model = track.coverUrl,
                            contentDescription = "${track.title} cover art",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)),
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(28.dp))
                        }
                    }
                }

                // Song info
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = NoirTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.singer,
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${track.languageName.ifBlank { track.languageCode }} · ${track.category}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CrimsonPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "· ${MusicClipHelper.formatSongRowClipLabel(track)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirTextMuted,
                        )
                    }
                }

                // Play/Pause preview button (48dp target)
                Surface(
                    onClick = onTogglePlay,
                    color = if (isPlaying) CrimsonPrimary else NoirSurface,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, CrimsonPrimary),
                    modifier = Modifier.size(48.dp).testTag("music_play_button_${track.id}"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isBuffering) {
                            CircularProgressIndicator(
                                color = NoirTextPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) "Pause preview" else "Play preview",
                                tint = NoirTextPrimary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }

            // Progress bar & seek slider when active
            if (isActive && totalMs > 0L) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Slider(
                        value = currentMs.toFloat(),
                        onValueChange = { onSeek(clipStartMs + it.toLong()) },
                        valueRange = 0f..totalMs.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = CrimsonPrimary,
                            activeTrackColor = CrimsonPrimary,
                            inactiveTrackColor = NoirBorder,
                        ),
                        modifier = Modifier.fillMaxWidth().height(28.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(formatDurationMs(currentMs), style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
                        Text(formatDurationMs(totalMs), style = MaterialTheme.typography.labelSmall, color = NoirTextMuted)
                    }
                }
            }

            val playbackError = playback.error
            if (isActive && !playbackError.isNullOrBlank()) {
                Text(
                    text = playbackError,
                    style = MaterialTheme.typography.labelSmall,
                    color = CrimsonPrimary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (track.licenseNote.isNotBlank()) track.licenseNote else "Licensed / Authorized",
                    style = MaterialTheme.typography.labelSmall,
                    color = SuccessGreen,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Button(
                    onClick = onUseTrack,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSelected) SuccessGreen else CrimsonPrimary,
                    ),
                    modifier = Modifier.height(48.dp).testTag("music_use_button_${track.id}"),
                ) {
                    if (isSelected) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = NoirBackground, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Selected", color = NoirBackground, maxLines = 1)
                    } else {
                        Text("Use Song", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun SongClipSelectorContent(
    track: MusicTrackRecord,
    player: MusicPreviewPlayer,
    playback: MusicPlaybackState,
    onBack: () -> Unit,
    onConfirmClip: (MusicTrackRecord) -> Unit,
    modifier: Modifier = Modifier,
) {
    val initialDuration = track.clipDurationSec
        .takeIf { it in MusicClipHelper.CLIP_DURATION_OPTIONS_SEC }
        ?: MusicClipHelper.DEFAULT_CLIP_DURATION_SEC
    var selectedDurationSec by remember(track.id) { mutableLongStateOf(initialDuration) }
    var startSec by remember(track.id) { mutableLongStateOf(track.clipStartSec.coerceAtLeast(0L)) }

    val knownSongDurationSec = maxOf(
        track.durationSec,
        if (playback.activeTrackId == track.id) playback.durationMs / 1000L else 0L,
        selectedDurationSec,
    )
    val maxStartSec = (knownSongDurationSec - selectedDurationSec).coerceAtLeast(0L)
    val safeStartSec = startSec.coerceIn(0L, maxStartSec)
    val endSec = safeStartSec + selectedDurationSec

    val isActive = playback.activeTrackId == track.id
    val isPlaying = isActive && playback.isPlaying
    val isBuffering = isActive && playback.isBuffering
    val isItunesPreview = track.id.startsWith("itunes_", ignoreCase = true)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Track header card
        Surface(
            color = NoirSurfaceElevated,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, NoirBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    color = CrimsonSoft,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(64.dp),
                ) {
                    if (track.coverUrl.isNotBlank() &&
                        (FirebaseStorageHelper.isRemoteHttpsUrl(track.coverUrl) || FirebaseStorageHelper.isLocalUploadableUri(track.coverUrl))
                    ) {
                        AsyncImage(
                            model = track.coverUrl,
                            contentDescription = "${track.title} cover art",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(30.dp))
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = NoirTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.singer,
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = MusicClipHelper.formatClipTiming(safeStartSec, selectedDurationSec),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = CrimsonPrimary,
                    )
                }
            }
        }

        // Clip duration chips: 15s, 30s, 60s
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Clip Duration",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = NoirTextPrimary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MusicClipHelper.CLIP_DURATION_OPTIONS_SEC.forEach { optionSec ->
                    val selected = selectedDurationSec == optionSec
                    Surface(
                        onClick = {
                            player.stop()
                            selectedDurationSec = optionSec
                            val nextMax = (knownSongDurationSec - optionSec).coerceAtLeast(0L)
                            if (startSec > nextMax) startSec = nextMax
                        },
                        color = if (selected) CrimsonPrimary else NoirSurfaceElevated,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, if (selected) CrimsonPrimary else NoirBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("clip_duration_$optionSec"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${optionSec}s",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) NoirTextPrimary else NoirTextSecondary,
                            )
                        }
                    }
                }
            }
        }

        // Waveform & start-time slider
        val waveformBars = remember(track.id) {
            val seed = track.id.hashCode()
            List(36) { idx ->
                val raw = kotlin.math.abs((seed * 31 + idx * 17) % 100)
                0.22f + (raw / 100f) * 0.78f
            }
        }
        val windowStartFrac = (safeStartSec.toFloat() / maxOf(knownSongDurationSec, 1L).toFloat()).coerceIn(0f, 1f)
        val windowEndFrac = (endSec.toFloat() / maxOf(knownSongDurationSec, 1L).toFloat()).coerceIn(windowStartFrac, 1f)
        val playheadFrac = if (isActive && playback.durationMs > 0L) {
            (playback.positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            -1f
        }

        Surface(
            color = NoirSurfaceElevated,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, NoirBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Slide to choose clip start",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = NoirTextPrimary,
                )
                Text(
                    text = MusicClipHelper.formatClipTiming(safeStartSec, selectedDurationSec),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = SuccessGreen,
                    modifier = Modifier.testTag("clip_window_readout"),
                )
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("clip_waveform_view"),
                ) {
                    val count = waveformBars.size
                    val slotW = size.width / count.toFloat()
                    val barW = (slotW * 0.58f).coerceAtLeast(3f)
                    val radius = CornerRadius(barW / 2f, barW / 2f)
                    waveformBars.forEachIndexed { idx, amp ->
                        val frac = (idx + 0.5f) / count.toFloat()
                        val insideClip = frac in windowStartFrac..windowEndFrac
                        val barH = (size.height * amp).coerceAtLeast(8f)
                        val x = idx * slotW + (slotW - barW) / 2f
                        val y = (size.height - barH) / 2f
                        drawRoundRect(
                            color = if (insideClip) CrimsonPrimary else NoirBorder,
                            topLeft = Offset(x, y),
                            size = Size(barW, barH),
                            cornerRadius = radius,
                        )
                    }
                    if (playheadFrac >= 0f) {
                        val px = playheadFrac * size.width
                        drawLine(
                            color = SuccessGreen,
                            start = Offset(px, 0f),
                            end = Offset(px, size.height),
                            strokeWidth = 3f,
                        )
                    }
                }
                Slider(
                    value = safeStartSec.toFloat(),
                    onValueChange = { raw ->
                        startSec = raw.toLong().coerceIn(0L, maxStartSec)
                    },
                    onValueChangeFinished = {
                        if (isPlaying) {
                            player.play(
                                trackId = track.id,
                                audioUrl = track.audioUrl,
                                fallbackDurationSec = track.durationSec,
                                loop = true,
                                clipStartMs = startSec.coerceIn(0L, maxStartSec) * 1000L,
                                clipDurationMs = selectedDurationSec * 1000L,
                            )
                        }
                    },
                    valueRange = 0f..maxOf(maxStartSec, 1L).toFloat(),
                    enabled = maxStartSec > 0L,
                    colors = SliderDefaults.colors(
                        thumbColor = CrimsonPrimary,
                        activeTrackColor = CrimsonPrimary,
                        inactiveTrackColor = NoirBorder,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("clip_start_slider"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        formatDurationSeconds(0L),
                        style = MaterialTheme.typography.labelSmall,
                        color = NoirTextMuted,
                    )
                    Text(
                        "Max start: ${formatDurationSeconds(maxStartSec)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NoirTextMuted,
                    )
                }
                if (isItunesPreview && (selectedDurationSec > 30L || safeStartSec + selectedDurationSec > 30L)) {
                    Text(
                        text = "iTunes preview is ~23–30s. The selected part will loop automatically to fill your full ${selectedDurationSec}s video.",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarningAmber,
                    )
                }
            }
        }

        val playbackError = playback.error
        if (isActive && !playbackError.isNullOrBlank()) {
            Text(
                text = playbackError,
                style = MaterialTheme.typography.bodySmall,
                color = CrimsonPrimary,
            )
        }

        // Preview clip button
        OutlinedButton(
            onClick = {
                player.togglePlayPause(
                    trackId = track.id,
                    audioUrl = track.audioUrl,
                    fallbackDurationSec = track.durationSec,
                    clipStartMs = safeStartSec * 1000L,
                    clipDurationMs = selectedDurationSec * 1000L,
                    loop = true,
                )
            },
            border = BorderStroke(1.dp, CrimsonPrimary),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("clip_preview_play_button"),
        ) {
            if (isBuffering) {
                CircularProgressIndicator(
                    color = CrimsonPrimary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Loading clip…", color = CrimsonPrimary)
            } else {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause clip preview" else "Play clip preview",
                    tint = CrimsonPrimary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (isPlaying) "Pause Clip Preview" else "Preview ${selectedDurationSec}s Clip",
                    color = CrimsonPrimary,
                )
            }
        }

        // Back / Confirm actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onBack,
                border = BorderStroke(1.dp, NoirBorder),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("clip_back_button"),
            ) {
                Text("Back", color = NoirTextPrimary)
            }
            Button(
                onClick = {
                    onConfirmClip(
                        track.copy(
                            clipStartSec = safeStartSec,
                            clipDurationSec = selectedDurationSec,
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("clip_confirm_button"),
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Confirm Clip", maxLines = 1)
            }
        }
    }
}
