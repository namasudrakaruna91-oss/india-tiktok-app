package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material3.RangeSlider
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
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
import com.example.ui.util.CameraRecordingHelper
import com.example.ui.util.MusicClipHelper
import com.example.ui.util.MusicPreviewPlayer
import com.example.ui.util.MusicTrimHelper
import com.example.ui.util.formatDurationMs
import com.example.ui.viewmodel.AppViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Pure filter helper so Music Library search/language/category logic can be unit tested cleanly.
 * Supports title, singer, album, all documented Indian/regional languages, Romanized aliases,
 * partial/typo matching, and explicit-content blocking.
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
    val ownerLibraryTracks by vm.musicTracks.collectAsState()
    val ownerConfig by vm.ownerControlConfig.collectAsState()
    val selectedForUpload by vm.selectedMusicForUpload.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember(context) { MusicPreviewPlayer(context.applicationContext, scope) }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var selectedLanguageCode by remember { mutableStateOf("All") }
    var selectedLanguageLabel by remember { mutableStateOf("All Languages") }
    var pendingClipTrack by remember { mutableStateOf<MusicTrackRecord?>(null) }

    BackHandler(enabled = pendingClipTrack != null) {
        player.stop()
        pendingClipTrack = null
    }

    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank()) {
            vm.searchOnlineMusic(initialQuery, immediate = true)
        } else {
            vm.searchOnlineMusic(
                rawQuery = "",
                immediate = true,
                languageCode = "All",
                languageName = "All Languages",
                useLanguageFallbacks = true,
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirBackground),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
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
                    pendingClipTrack != null -> "Trim Music Segment"
                    pickerMode -> "Search & Select Song"
                    else -> "Music Library & Search"
                },
                subtitle = if (pendingClipTrack != null) {
                    "Drag START & END markers, preview, and apply"
                } else {
                    "Authorized Library + iTunes & Audius previews"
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
                    ownerTracks = ownerLibraryTracks,
                    query = query,
                    selectedLanguageCode = selectedLanguageCode,
                    selectedLanguageLabel = selectedLanguageLabel,
                    onQueryChange = { next ->
                        query = next
                        player.stop()
                        vm.searchOnlineMusic(
                            rawQuery = next,
                            languageCode = selectedLanguageCode,
                            languageName = selectedLanguageLabel,
                            useLanguageFallbacks = next.isBlank(),
                        )
                    },
                    onQuickLanguage = { langCode, langName, _ ->
                        selectedLanguageCode = langCode
                        selectedLanguageLabel = langName
                        player.stop()
                        vm.searchOnlineMusic(
                            rawQuery = query,
                            immediate = true,
                            languageCode = langCode,
                            languageName = langName,
                            useLanguageFallbacks = query.isBlank(),
                        )
                    },
                    onRetry = {
                        player.stop()
                        vm.searchOnlineMusic(
                            rawQuery = query,
                            immediate = true,
                            languageCode = selectedLanguageCode,
                            languageName = selectedLanguageLabel,
                            useLanguageFallbacks = query.isBlank(),
                        )
                    },
                    onClear = {
                        query = ""
                        selectedLanguageCode = "All"
                        selectedLanguageLabel = "All Languages"
                        player.stop()
                        vm.searchOnlineMusic(
                            rawQuery = "",
                            immediate = true,
                            languageCode = "All",
                            languageName = "All Languages",
                            useLanguageFallbacks = true,
                        )
                    },
                    player = player,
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
    val ownerLibraryTracks by vm.musicTracks.collectAsState()
    val selectedForUpload by vm.selectedMusicForUpload.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember(context) { MusicPreviewPlayer(context.applicationContext, scope) }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    var query by remember { mutableStateOf("") }
    var selectedLanguageCode by remember { mutableStateOf("All") }
    var selectedLanguageLabel by remember { mutableStateOf("All Languages") }
    var pendingClipTrack by remember { mutableStateOf<MusicTrackRecord?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    BackHandler(enabled = pendingClipTrack != null) {
        player.stop()
        pendingClipTrack = null
    }

    LaunchedEffect(Unit) {
        vm.searchOnlineMusic(
            rawQuery = "",
            immediate = true,
            languageCode = "All",
            languageName = "All Languages",
            useLanguageFallbacks = true,
        )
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
                .fillMaxHeight(0.90f),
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
                            if (pendingClipTrack != null) "Trim Music Segment" else "Pick & Trim Music",
                            style = MaterialTheme.typography.titleMedium,
                            color = NoirTextPrimary,
                        )
                        Text(
                            if (pendingClipTrack != null) {
                                "Drag START & END markers, preview, and apply"
                            } else {
                                "Library + iTunes & Audius authorized previews"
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
                    ownerTracks = ownerLibraryTracks,
                    query = query,
                    selectedLanguageCode = selectedLanguageCode,
                    selectedLanguageLabel = selectedLanguageLabel,
                    onQueryChange = { next ->
                        query = next
                        player.stop()
                        vm.searchOnlineMusic(
                            rawQuery = next,
                            languageCode = selectedLanguageCode,
                            languageName = selectedLanguageLabel,
                            useLanguageFallbacks = next.isBlank(),
                        )
                    },
                    onQuickLanguage = { langCode, langName, _ ->
                        selectedLanguageCode = langCode
                        selectedLanguageLabel = langName
                        player.stop()
                        vm.searchOnlineMusic(
                            rawQuery = query,
                            immediate = true,
                            languageCode = langCode,
                            languageName = langName,
                            useLanguageFallbacks = query.isBlank(),
                        )
                    },
                    onRetry = {
                        player.stop()
                        vm.searchOnlineMusic(
                            rawQuery = query,
                            immediate = true,
                            languageCode = selectedLanguageCode,
                            languageName = selectedLanguageLabel,
                            useLanguageFallbacks = query.isBlank(),
                        )
                    },
                    onClear = {
                        query = ""
                        selectedLanguageCode = "All"
                        selectedLanguageLabel = "All Languages"
                        player.stop()
                        vm.searchOnlineMusic(
                            rawQuery = "",
                            immediate = true,
                            languageCode = "All",
                            languageName = "All Languages",
                            useLanguageFallbacks = true,
                        )
                    },
                    player = player,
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
    ownerTracks: List<MusicTrackRecord>,
    query: String,
    selectedLanguageCode: String,
    selectedLanguageLabel: String,
    onQueryChange: (String) -> Unit,
    onQuickLanguage: (String, String, String) -> Unit,
    onRetry: () -> Unit,
    onClear: () -> Unit,
    player: MusicPreviewPlayer,
    selectedTrackId: String,
    isVerifiedOwner: Boolean,
    onTogglePlay: (MusicTrackRecord) -> Unit,
    onUseTrack: (MusicTrackRecord) -> Unit,
    onOpenOwnerMusic: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    // Always merge newly added Owner Firestore MusicTracks ahead of online search results.
    val onlineTracks = remember(searchState) {
        (searchState as? MusicSearchUiState.Success)?.tracks.orEmpty()
    }
    val mergedTracks = remember(ownerTracks, onlineTracks, query, selectedLanguageCode) {
        OnlineMusicSearchCoordinator.mergeOwnerAndOnlineTracks(
            ownerTracks = ownerTracks,
            onlineTracks = onlineTracks,
            query = query,
            languageCode = selectedLanguageCode,
        )
    }
    val listState = rememberLazyListState()
    val chips = remember { OnlineMusicSearchCoordinator.languageChips }

    Column(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NoirInputField(
                value = query,
                onValueChange = onQueryChange,
                placeholderText = "Search song title, singer, album, or language",
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search music", tint = NoirTextSecondary) },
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

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(chips, key = { it.code }, contentType = { "lang_chip" }) { chip ->
                    val tagSuffix = chip.label.lowercase().replace(" ", "_")
                    MusicFilterChip(
                        label = chip.label,
                        selected = selectedLanguageCode.equals(chip.code, ignoreCase = true),
                        testTag = "music_quick_$tagSuffix",
                    ) {
                        onQuickLanguage(chip.code, chip.label, chip.searchQuery)
                    }
                }
            }

            if (isVerifiedOwner && onOpenOwnerMusic != null) {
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

            if (mergedTracks.isNotEmpty()) {
                val filterLabel = query.ifBlank { selectedLanguageLabel }
                Text(
                    "${mergedTracks.size} song${if (mergedTracks.size == 1) "" else "s"} matching \"$filterLabel\"",
                    style = MaterialTheme.typography.labelLarge,
                    color = NoirTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        when {
            searchState is MusicSearchUiState.Loading && mergedTracks.isEmpty() -> {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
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
                                "Searching authorized Music Library, iTunes & Audius for \"${searchState.query}\"…",
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirTextSecondary,
                            )
                        }
                    }
                }
            }

            mergedTracks.isNotEmpty() -> {
                if (searchState is MusicSearchUiState.Loading) {
                    LinearProgressIndicator(
                        color = CrimsonPrimary,
                        trackColor = NoirBackground,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    )
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                        .testTag("music_results_list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = mergedTracks,
                        key = { it.id },
                        contentType = { "music_track_row" },
                    ) { track ->
                        val toggleLambda = remember(track.id, onTogglePlay) { { onTogglePlay(track) } }
                        val useLambda = remember(track.id, onUseTrack) { { onUseTrack(track) } }
                        MusicTrackCard(
                            track = track,
                            player = player,
                            isSelected = track.id == selectedTrackId,
                            onTogglePlay = toggleLambda,
                            onUseTrack = useLambda,
                        )
                    }
                }
                ActiveTrackPreviewBar(player = player, tracks = mergedTracks)
            }

            searchState is MusicSearchUiState.Error -> {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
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
                                "Music Search Error",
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

            searchState is MusicSearchUiState.Empty -> {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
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
                                contentDescription = "No matching songs",
                                tint = CrimsonPrimary,
                                modifier = Modifier.size(38.dp),
                            )
                            Text(
                                text = "No matching songs found",
                                style = MaterialTheme.typography.titleLarge,
                                color = NoirTextPrimary,
                            )
                            Text(
                                text = "No authorized songs matched \"${searchState.query}\" in the Music Library, iTunes, or Audius. Try another title, singer, album, or tap All Languages.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirTextSecondary,
                            )
                            OutlinedButton(
                                onClick = onClear,
                                border = BorderStroke(1.dp, CrimsonPrimary),
                                modifier = Modifier.height(48.dp),
                            ) {
                                Text("Reset Search & Language", color = CrimsonPrimary)
                            }
                        }
                    }
                }
            }

            else -> {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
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
                            Text("Search Authorized Music", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                            Text(
                                "Search by song title, singer, album, or language (Assamese, Hindi, Bengali, English, and more). Shows songs available in the Music Library plus authorized iTunes and Audius previews.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirTextSecondary,
                            )
                        }
                    }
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

private val MUSIC_ROW_HEIGHT = 152.dp

private data class RowPlayUiState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
)

@Composable
fun MusicTrackCard(
    track: MusicTrackRecord,
    player: MusicPreviewPlayer,
    isSelected: Boolean,
    onTogglePlay: () -> Unit,
    onUseTrack: () -> Unit,
) {
    val context = LocalContext.current
    val durationLabel = remember(track.id, track.durationSec) {
        if (track.durationSec > 0L) CameraRecordingHelper.formatMmSs(track.durationSec) else "02:00"
    }
    val artistAndAlbum = remember(track.singer, track.album) {
        if (track.album.isNotBlank()) "${track.singer} · ${track.album}" else track.singer
    }
    val metaLabel = remember(track.languageName, track.languageCode, track.category) {
        "${track.languageName.ifBlank { track.languageCode }} · ${track.category}"
    }
    val imageRequest = remember(track.coverUrl, context) {
        if (track.coverUrl.isNotBlank() &&
            (FirebaseStorageHelper.isRemoteHttpsUrl(track.coverUrl) || FirebaseStorageHelper.isLocalUploadableUri(track.coverUrl))
        ) {
            ImageRequest.Builder(context)
                .data(track.coverUrl)
                .size(174)
                .crossfade(false)
                .memoryCacheKey(track.coverUrl)
                .diskCacheKey(track.coverUrl)
                .build()
        } else {
            null
        }
    }

    val isThisRowPlaying by remember(player, track.id) {
        player.state
            .map { it.activeTrackId == track.id && it.isPlaying }
            .distinctUntilChanged()
    }.collectAsState(initial = false)

    Surface(
        onClick = onUseTrack,
        color = NoirSurfaceElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (isSelected || isThisRowPlaying) CrimsonPrimary else NoirBorder),
        modifier = Modifier
            .fillMaxWidth()
            .height(MUSIC_ROW_HEIGHT)
            .clipToBounds()
            .testTag("music_track_card_${track.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().height(64.dp),
            ) {
                Surface(
                    color = CrimsonSoft,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.size(58.dp).clipToBounds(),
                ) {
                    if (imageRequest != null) {
                        AsyncImage(
                            model = imageRequest,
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

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = NoirTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = artistAndAlbum,
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = metaLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = CrimsonPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Text(
                            text = "· $durationLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirTextMuted,
                            maxLines = 1,
                        )
                    }
                }

                TrackPlayButton(
                    trackId = track.id,
                    player = player,
                    onTogglePlay = onTogglePlay,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (track.licenseNote.isNotBlank()) track.licenseNote else "Authorized Library Track",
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
                        Text("Trim & Use", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackPlayButton(
    trackId: String,
    player: MusicPreviewPlayer,
    onTogglePlay: () -> Unit,
) {
    val rowPlayState by remember(player, trackId) {
        player.state
            .map { state ->
                if (state.activeTrackId == trackId) {
                    RowPlayUiState(isPlaying = state.isPlaying, isBuffering = state.isBuffering)
                } else {
                    RowPlayUiState()
                }
            }
            .distinctUntilChanged()
    }.collectAsState(initial = RowPlayUiState())

    Surface(
        onClick = onTogglePlay,
        color = if (rowPlayState.isPlaying) CrimsonPrimary else NoirSurface,
        shape = CircleShape,
        border = BorderStroke(1.dp, CrimsonPrimary),
        modifier = Modifier.size(48.dp).testTag("music_play_button_$trackId"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (rowPlayState.isBuffering) {
                CircularProgressIndicator(
                    color = NoirTextPrimary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Icon(
                    imageVector = if (rowPlayState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (rowPlayState.isPlaying) "Pause preview" else "Play preview",
                    tint = NoirTextPrimary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun ActiveTrackPreviewBar(
    player: MusicPreviewPlayer,
    tracks: List<MusicTrackRecord>,
) {
    val playback by player.state.collectAsState()
    val activeTrackId = playback.activeTrackId
    if (activeTrackId.isBlank()) return
    val activeTrack = remember(activeTrackId, tracks) { tracks.firstOrNull { it.id == activeTrackId } } ?: return
    val clipStartMs = playback.clipStartMs
    val totalMs = if (playback.clipEndMs > playback.clipStartMs) {
        playback.clipEndMs - playback.clipStartMs
    } else {
        MusicClipHelper.effectiveClipDurationSec(activeTrack) * 1000L
    }
    val currentMs = (playback.positionMs - clipStartMs).coerceIn(0L, maxOf(totalMs, 1L))

    Surface(
        color = NoirSurface,
        border = BorderStroke(1.dp, NoirBorder),
        modifier = Modifier.fillMaxWidth().testTag("music_active_preview_bar"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${activeTrack.title} · ${activeTrack.singer}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = NoirTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${formatDurationMs(currentMs)} / ${formatDurationMs(totalMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirTextSecondary,
                )
            }
            if (totalMs > 0L) {
                Slider(
                    value = currentMs.toFloat(),
                    onValueChange = { player.seekTo(clipStartMs + it.toLong()) },
                    valueRange = 0f..totalMs.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = CrimsonPrimary,
                        activeTrackColor = CrimsonPrimary,
                        inactiveTrackColor = NoirBorder,
                    ),
                    modifier = Modifier.fillMaxWidth().height(28.dp),
                )
            }
            val playbackError = playback.error
            if (!playbackError.isNullOrBlank()) {
                Text(
                    text = playbackError,
                    style = MaterialTheme.typography.labelSmall,
                    color = CrimsonPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Full dual-handle music trimmer with:
 * - Complete song timeline waveform and two draggable START and END markers
 * - Accessible RangeSlider fallback for exact start/end selection
 * - MM:SS start, end, and selected duration readouts
 * - Play / Pause / Preview (plays ONLY the selected segment)
 * - Independent Music Volume preview slider
 * - Apply Music button
 */
@Composable
private fun SongClipSelectorContent(
    track: MusicTrackRecord,
    player: MusicPreviewPlayer,
    onBack: () -> Unit,
    onConfirmClip: (MusicTrackRecord) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playback by player.state.collectAsState()
    val isItunesPreview = track.id.startsWith("itunes_", ignoreCase = true)

    val detectedDurationSec = if (playback.activeTrackId == track.id && playback.durationMs >= 1000L) {
        playback.durationMs / 1000L
    } else {
        0L
    }
    val timelineDurationSec = maxOf(
        detectedDurationSec,
        track.durationSec.takeIf { it > 0L } ?: 120L,
        MusicTrimHelper.MIN_TRIM_DURATION_SEC + 1L,
    )

    val initialRange = remember(track.id) {
        val reqStart = track.clipStartSec.coerceAtLeast(0L)
        val reqDur = if (track.clipDurationSec > 0L) track.clipDurationSec else minOf(120L, timelineDurationSec)
        MusicTrimHelper.clampTrimRange(
            trackDurationSec = timelineDurationSec,
            requestedStartSec = reqStart,
            requestedEndSec = reqStart + reqDur,
        )
    }

    var startSec by remember(track.id) { mutableLongStateOf(initialRange.startSec) }
    var endSec by remember(track.id) { mutableLongStateOf(initialRange.endSec) }
    var userAdjustedTrim by remember(track.id) { mutableStateOf(false) }
    var musicVolumePct by remember(track.id) {
        mutableIntStateOf(CameraRecordingHelper.clampVolumePct(track.musicVolumePct))
    }

    LaunchedEffect(detectedDurationSec) {
        if (!userAdjustedTrim && track.clipDurationSec <= 0L && detectedDurationSec > endSec && endSec < MusicTrimHelper.MAX_TRIM_DURATION_SEC) {
            val next = MusicTrimHelper.clampTrimRange(
                trackDurationSec = maxOf(timelineDurationSec, detectedDurationSec),
                requestedStartSec = startSec,
                requestedEndSec = minOf(MusicTrimHelper.MAX_TRIM_DURATION_SEC, detectedDurationSec),
            )
            startSec = next.startSec
            endSec = next.endSec
        }
    }

    val clamped = MusicTrimHelper.clampTrimRange(
        trackDurationSec = timelineDurationSec,
        requestedStartSec = startSec,
        requestedEndSec = endSec,
    )
    val safeStartSec = clamped.startSec
    val safeEndSec = clamped.endSec
    val selectedDurationSec = clamped.durationSec

    val isActive = playback.activeTrackId == track.id
    val isPlaying = isActive && playback.isPlaying
    val isBuffering = isActive && playback.isBuffering

    fun replaySelectedSegment() {
        player.setVolume(CameraRecordingHelper.volumePctToFloat(musicVolumePct))
        player.play(
            trackId = track.id,
            audioUrl = track.audioUrl,
            fallbackDurationSec = timelineDurationSec,
            loop = true,
            clipStartMs = safeStartSec * 1000L,
            clipDurationMs = selectedDurationSec * 1000L,
        )
    }

    LaunchedEffect(musicVolumePct) {
        player.setVolume(CameraRecordingHelper.volumePctToFloat(musicVolumePct))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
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
                        text = if (track.album.isNotBlank()) "${track.singer} · ${track.album}" else track.singer,
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Selected: ${MusicTrimHelper.formatTrimRangeLabel(safeStartSec, safeEndSec)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = SuccessGreen,
                        modifier = Modifier.testTag("clip_window_readout"),
                    )
                }
            }
        }

        // Complete song timeline with TWO draggable START and END markers
        val waveformBars = remember(track.id) {
            val seed = track.id.hashCode()
            List(48) { idx ->
                val raw = kotlin.math.abs((seed * 31 + idx * 17) % 100)
                0.20f + (raw / 100f) * 0.80f
            }
        }
        val windowStartFrac = (safeStartSec.toFloat() / timelineDurationSec.toFloat()).coerceIn(0f, 1f)
        val windowEndFrac = (safeEndSec.toFloat() / timelineDurationSec.toFloat()).coerceIn(windowStartFrac, 1f)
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
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Drag START & END markers",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = NoirTextPrimary,
                    )
                    Text(
                        text = "Length: ${CameraRecordingHelper.formatMmSs(selectedDurationSec)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = CrimsonPrimary,
                        modifier = Modifier.testTag("trim_selected_duration"),
                    )
                }

                // Dual-marker draggable timeline bar
                val density = LocalDensity.current
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(86.dp)
                        .testTag("trim_timeline_container"),
                ) {
                    val trackWidthPx = with(density) { (maxWidth - 48.dp).toPx().coerceAtLeast(1f) }
                    val startOffsetPx = (windowStartFrac * trackWidthPx).roundToInt()
                    val endOffsetPx = (windowEndFrac * trackWidthPx).roundToInt()

                    // Waveform Canvas
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 14.dp)
                            .height(58.dp)
                            .testTag("clip_waveform_view"),
                    ) {
                        val count = waveformBars.size
                        val slotW = size.width / count.toFloat()
                        val barW = (slotW * 0.56f).coerceAtLeast(3f)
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
                                strokeWidth = 4f,
                            )
                        }
                    }

                    // Draggable START handle (48dp touch target)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .offset { IntOffset(startOffsetPx, 0) }
                            .size(width = 48.dp, height = 86.dp)
                            .pointerInput(timelineDurationSec, trackWidthPx, safeEndSec) {
                                detectHorizontalDragGestures(
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        val deltaSec = (dragAmount / trackWidthPx) * timelineDurationSec
                                        val candidateStart = (safeStartSec + deltaSec).roundToLong()
                                        val next = MusicTrimHelper.clampTrimRange(
                                            trackDurationSec = timelineDurationSec,
                                            requestedStartSec = candidateStart,
                                            requestedEndSec = safeEndSec,
                                        )
                                        userAdjustedTrim = true
                                        startSec = next.startSec
                                        endSec = next.endSec
                                    },
                                    onDragEnd = {
                                        if (isPlaying) replaySelectedSegment()
                                    },
                                )
                            }
                            .testTag("trim_start_handle"),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(color = SuccessGreen, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = "S",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = NoirBackground,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(54.dp)
                                    .background(SuccessGreen, RoundedCornerShape(2.dp)),
                            )
                        }
                    }

                    // Draggable END handle (48dp touch target)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .offset { IntOffset(endOffsetPx, 0) }
                            .size(width = 48.dp, height = 86.dp)
                            .pointerInput(timelineDurationSec, trackWidthPx, safeStartSec) {
                                detectHorizontalDragGestures(
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        val deltaSec = (dragAmount / trackWidthPx) * timelineDurationSec
                                        val candidateEnd = (safeEndSec + deltaSec).roundToLong()
                                        val next = MusicTrimHelper.clampTrimRange(
                                            trackDurationSec = timelineDurationSec,
                                            requestedStartSec = safeStartSec,
                                            requestedEndSec = candidateEnd,
                                        )
                                        userAdjustedTrim = true
                                        startSec = next.startSec
                                        endSec = next.endSec
                                    },
                                    onDragEnd = {
                                        if (isPlaying) replaySelectedSegment()
                                    },
                                )
                            }
                            .testTag("trim_end_handle"),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(color = WarningAmber, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = "E",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = NoirBackground,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(54.dp)
                                    .background(WarningAmber, RoundedCornerShape(2.dp)),
                            )
                        }
                    }
                }

                // Exact dual-thumb RangeSlider synchronized with the draggable markers
                RangeSlider(
                    value = safeStartSec.toFloat()..safeEndSec.toFloat(),
                    onValueChange = { range ->
                        val next = MusicTrimHelper.clampTrimRange(
                            trackDurationSec = timelineDurationSec,
                            requestedStartSec = range.start.roundToLong(),
                            requestedEndSec = range.endInclusive.roundToLong(),
                        )
                        userAdjustedTrim = true
                        startSec = next.startSec
                        endSec = next.endSec
                    },
                    onValueChangeFinished = {
                        if (isPlaying) replaySelectedSegment()
                    },
                    valueRange = 0f..timelineDurationSec.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = CrimsonPrimary,
                        activeTrackColor = CrimsonPrimary,
                        inactiveTrackColor = NoirBorder,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("trim_range_slider"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "START: ${CameraRecordingHelper.formatMmSs(safeStartSec)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = SuccessGreen,
                        modifier = Modifier.testTag("trim_start_label"),
                    )
                    Text(
                        text = "END: ${CameraRecordingHelper.formatMmSs(safeEndSec)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = WarningAmber,
                        modifier = Modifier.testTag("trim_end_label"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("00:00", style = MaterialTheme.typography.labelSmall, color = NoirTextMuted)
                    Text("Total: ${CameraRecordingHelper.formatMmSs(timelineDurationSec)}", style = MaterialTheme.typography.labelSmall, color = NoirTextMuted)
                }

                // Independent preview Music Volume control
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Preview Music Volume", style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
                        Text("${musicVolumePct}%", style = MaterialTheme.typography.labelSmall, color = SuccessGreen)
                    }
                    Slider(
                        value = musicVolumePct.toFloat(),
                        onValueChange = { musicVolumePct = CameraRecordingHelper.clampVolumePct(it.roundToInt()) },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = SuccessGreen,
                            activeTrackColor = SuccessGreen,
                            inactiveTrackColor = NoirBorder,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("trim_volume_slider"),
                    )
                }

                if (isItunesPreview && playback.durationMs in 1000L until (selectedDurationSec * 1000L)) {
                    Text(
                        text = "Note: This iTunes clip is ${CameraRecordingHelper.formatMmSs(playback.durationMs / 1000L)} long and loops to fill your cut. Pick a full online (Audius) or Library song to cut up to 2:00 without looping.",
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

        // Play / Pause / Preview Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = {
                    player.setVolume(CameraRecordingHelper.volumePctToFloat(musicVolumePct))
                    player.togglePlayPause(
                        trackId = track.id,
                        audioUrl = track.audioUrl,
                        fallbackDurationSec = timelineDurationSec,
                        clipStartMs = safeStartSec * 1000L,
                        clipDurationMs = selectedDurationSec * 1000L,
                        loop = true,
                    )
                },
                border = BorderStroke(1.dp, CrimsonPrimary),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("clip_preview_play_button"),
            ) {
                if (isBuffering) {
                    CircularProgressIndicator(color = CrimsonPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Loading…", color = CrimsonPrimary)
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause preview" else "Play selected music segment",
                        tint = CrimsonPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isPlaying) "Pause" else "Play", color = CrimsonPrimary)
                }
            }
            OutlinedButton(
                onClick = { replaySelectedSegment() },
                border = BorderStroke(1.dp, SuccessGreen),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("trim_preview_segment_button"),
            ) {
                Text("Preview ${CameraRecordingHelper.formatMmSs(selectedDurationSec)}", color = SuccessGreen, maxLines = 1)
            }
        }

        // Back / Apply Music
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
                            musicVolumePct = musicVolumePct,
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
                Text("Apply Music", maxLines = 1)
            }
        }
    }
}
