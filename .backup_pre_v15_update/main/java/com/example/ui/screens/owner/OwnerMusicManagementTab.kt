package com.example.ui.screens.owner

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.FirebaseStorageHelper
import com.example.data.MusicTrackRecord
import com.example.data.SeedCatalog
import com.example.ui.screens.NoirInputField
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
import com.example.ui.util.MediaPickerHelper
import com.example.ui.util.MusicPreviewPlayer
import com.example.ui.util.formatDurationSeconds
import com.example.ui.viewmodel.AppViewModel

private data class PickedFileInfo(
    val uri: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val durationSec: Long = 0L,
)

private fun formatBytesLabel(bytes: Long): String = MediaPickerHelper.formatFileSizeLabel(bytes)

@Composable
fun OwnerMusicManagementTab(vm: AppViewModel) {
    if (!vm.isVerifiedOwner) {
        Surface(
            color = CrimsonSoft,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Filled.Lock, contentDescription = "Owner restricted", tint = CrimsonPrimary)
                Text("Only the authorized Owner can add, edit, or remove music tracks.", color = NoirTextPrimary)
            }
        }
        return
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tracks by vm.ownerMusicTracks.collectAsState()
    val player = remember(context) { MusicPreviewPlayer(context, scope) }
    val playback by player.state.collectAsState()

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    var editingTrack by remember { mutableStateOf<MusicTrackRecord?>(null) }
    var deleteTarget by remember { mutableStateOf<MusicTrackRecord?>(null) }

    var title by remember { mutableStateOf("") }
    var singer by remember { mutableStateOf("") }
    var languageCode by remember { mutableStateOf("as") }
    var languageName by remember { mutableStateOf("Assamese") }
    var category by remember { mutableStateOf(SeedCatalog.musicCategories.first()) }
    var durationInput by remember { mutableStateOf("") }
    var audioUrlInput by remember { mutableStateOf("") }
    var coverUrlInput by remember { mutableStateOf("") }
    var licenseNote by remember { mutableStateOf("") }
    var copyrightConfirmed by remember { mutableStateOf(false) }
    var active by remember { mutableStateOf(true) }

    var pickedAudio by remember { mutableStateOf<PickedFileInfo?>(null) }
    var pickedCover by remember { mutableStateOf<PickedFileInfo?>(null) }
    var audioError by remember { mutableStateOf<String?>(null) }
    var coverError by remember { mutableStateOf<String?>(null) }

    var isSaving by remember { mutableStateOf(false) }
    var saveProgress by remember { mutableStateOf<Float?>(null) }
    var saveStage by remember { mutableStateOf("") }

    fun resetForm() {
        editingTrack = null
        title = ""
        singer = ""
        languageCode = "as"
        languageName = "Assamese"
        category = SeedCatalog.musicCategories.first()
        durationInput = ""
        audioUrlInput = ""
        coverUrlInput = ""
        licenseNote = ""
        copyrightConfirmed = false
        active = true
        pickedAudio = null
        pickedCover = null
        audioError = null
        coverError = null
        saveProgress = null
        saveStage = ""
    }

    fun loadForEdit(track: MusicTrackRecord) {
        editingTrack = track
        title = track.title
        singer = track.singer
        languageCode = track.languageCode.ifBlank { "en-IN" }
        languageName = track.languageName.ifBlank { track.languageCode }
        category = track.category.ifBlank { "General" }
        durationInput = if (track.durationSec > 0L) track.durationSec.toString() else ""
        audioUrlInput = track.audioUrl
        coverUrlInput = track.coverUrl
        licenseNote = track.licenseNote
        copyrightConfirmed = track.copyrightConfirmed
        active = track.active
        pickedAudio = null
        pickedCover = null
        audioError = null
        coverError = null
    }

    fun acceptPickedAudioUri(uri: Uri, source: String) {
        val appContext = context.applicationContext
        audioError = null
        scope.launch {
            try {
                val meta = MediaPickerHelper.queryResolvedMediaMetaAsync(
                    context = appContext,
                    uri = uri,
                    fallbackMime = "audio/mpeg",
                    sourceLabel = source,
                    readDuration = true,
                )
                val err = FirebaseStorageHelper.validateMusicAudio(
                    mimeType = meta.mimeType,
                    sizeBytes = meta.sizeBytes,
                    fileName = meta.fileName,
                ).exceptionOrNull()?.localizedMessage
                pickedAudio = PickedFileInfo(meta.uri.toString(), meta.fileName, meta.mimeType, meta.sizeBytes, meta.durationSec)
                audioError = err
                if (err == null) {
                    if (meta.durationSec > 0L) durationInput = meta.durationSec.toString()
                    if (title.isBlank()) title = meta.fileName.substringBeforeLast('.')
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                audioError = MediaPickerHelper.formatUploadThrowable(t, "Unable to read the selected audio file.")
            }
        }
    }

    fun acceptPickedCoverUri(uri: Uri, source: String) {
        val appContext = context.applicationContext
        coverError = null
        scope.launch {
            try {
                val meta = MediaPickerHelper.queryResolvedMediaMetaAsync(
                    context = appContext,
                    uri = uri,
                    fallbackMime = "image/jpeg",
                    sourceLabel = source,
                )
                val err = FirebaseStorageHelper.validateUploadSizeAndMime(
                    mimeType = meta.mimeType,
                    sizeBytes = meta.sizeBytes,
                    fileName = meta.fileName,
                ).exceptionOrNull()?.localizedMessage
                val notImageErr = if (!MediaPickerHelper.isSupportedPhoto(meta.mimeType, meta.fileName)) {
                    "Cover must be an image file (JPG, PNG, WEBP, GIF, or HEIC)."
                } else null
                pickedCover = PickedFileInfo(meta.uri.toString(), meta.fileName, meta.mimeType, meta.sizeBytes)
                coverError = notImageErr ?: err
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                coverError = MediaPickerHelper.formatUploadThrowable(t, "Unable to read the selected cover image.")
            }
        }
    }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) acceptPickedAudioUri(uri, "Files")
    }

    val audioAllFilesPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) acceptPickedAudioUri(uri, "All Files")
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) acceptPickedCoverUri(uri, "Gallery")
    }

    val coverFilesPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) acceptPickedCoverUri(uri, "Files")
    }

    val coverAllFilesPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) acceptPickedCoverUri(uri, "All Files")
    }

    val canSubmit = !isSaving &&
        title.isNotBlank() &&
        singer.isNotBlank() &&
        copyrightConfirmed &&
        audioError == null &&
        coverError == null

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Owner Music Management", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Text(
                "Add, edit, or remove authorized/licensed songs. Supports Assamese, Hindi, English, and all Indian languages. Only the Owner can manage MusicTracks.",
                style = MaterialTheme.typography.bodySmall,
                color = NoirTextSecondary,
            )
        }

        // Add / Edit Form Card
        item {
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, if (editingTrack != null) CrimsonPrimary else NoirBorder),
                modifier = Modifier.fillMaxWidth().testTag("owner_music_form_card"),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val activeEdit = editingTrack
                        Text(
                            text = if (activeEdit != null) "Edit Song: ${activeEdit.title}" else "Add Authorized Song",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (activeEdit != null) CrimsonPrimary else NoirTextPrimary,
                        )
                        if (editingTrack != null) {
                            TextButton(onClick = { resetForm() }) {
                                Text("Cancel Edit", color = NoirTextSecondary)
                            }
                        }
                    }

                    NoirInputField(
                        value = title,
                        onValueChange = { title = it },
                        labelText = "Song Title *",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("owner_music_title_input"),
                    )
                    NoirInputField(
                        value = singer,
                        onValueChange = { singer = it },
                        labelText = "Singer / Artist *",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("owner_music_singer_input"),
                    )

                    Text("Language Quick Pick", style = MaterialTheme.typography.labelLarge, color = NoirTextSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(SeedCatalog.featuredMusicLanguages, key = { it.first }) { (code, name) ->
                            val sel = languageCode == code
                            Surface(
                                onClick = {
                                    languageCode = code
                                    languageName = name
                                },
                                color = if (sel) CrimsonPrimary else NoirSurface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, if (sel) CrimsonPrimary else NoirBorder),
                                modifier = Modifier.height(48.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                    Text(name, style = MaterialTheme.typography.labelMedium, color = NoirTextPrimary)
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        NoirInputField(
                            value = languageCode,
                            onValueChange = { languageCode = it },
                            labelText = "Lang Code",
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        NoirInputField(
                            value = languageName,
                            onValueChange = { languageName = it },
                            labelText = "Language Name",
                            singleLine = true,
                            modifier = Modifier.weight(1.4f),
                        )
                    }

                    Text("Music Category", style = MaterialTheme.typography.labelLarge, color = NoirTextSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(SeedCatalog.musicCategories, key = { it }) { cat ->
                            val sel = category == cat
                            Surface(
                                onClick = { category = cat },
                                color = if (sel) CrimsonPrimary else NoirSurface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, if (sel) CrimsonPrimary else NoirBorder),
                                modifier = Modifier.height(48.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                    Text(cat, style = MaterialTheme.typography.labelMedium, color = NoirTextPrimary)
                                }
                            }
                        }
                    }

                    NoirInputField(
                        value = durationInput,
                        onValueChange = { durationInput = it.filter { ch -> ch.isDigit() }.take(4) },
                        labelText = "Duration (seconds, max 600 / 10 min)",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Audio File Picker (explicit MP3/M4A/AAC/WAV/OGG/FLAC MIME types + All Files fallback)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                MediaPickerHelper.safeLaunchPicker(
                                    action = { audioPicker.launch(MediaPickerHelper.AUDIO_MIME_TYPES) },
                                    fallbackAction = { audioAllFilesPicker.launch("*/*") },
                                    onError = { audioError = it },
                                )
                            },
                            border = BorderStroke(1.dp, if (audioError != null) CrimsonPrimary else NoirBorder),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("owner_music_pick_audio_button"),
                        ) {
                            Icon(Icons.Filled.AudioFile, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = pickedAudio?.let { "Audio: ${it.name} (${formatBytesLabel(it.sizeBytes)})" }
                                    ?: "Pick MP3 / Audio",
                                color = NoirTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                MediaPickerHelper.safeLaunchPicker(
                                    action = { audioAllFilesPicker.launch("*/*") },
                                    onError = { audioError = it },
                                )
                            },
                            border = BorderStroke(1.dp, NoirBorder),
                            modifier = Modifier.height(48.dp).testTag("owner_music_pick_audio_all_files_button"),
                        ) {
                            Text("All Files", color = NoirTextSecondary, maxLines = 1)
                        }
                    }
                    Text(MediaPickerHelper.AUDIO_PICKER_HINT, style = MaterialTheme.typography.labelSmall, color = WarningAmber)
                    audioError?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = CrimsonPrimary, modifier = Modifier.testTag("owner_music_audio_error"))
                    }

                    NoirInputField(
                        value = audioUrlInput,
                        onValueChange = { audioUrlInput = it },
                        labelText = "Or Authorized HTTPS Audio URL (optional)",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Cover Art Picker (Photo Picker + Files fallback)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                if (MediaPickerHelper.isSystemPhotoPickerAvailable(context)) {
                                    MediaPickerHelper.safeLaunchPicker(
                                        action = { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                        fallbackAction = { coverFilesPicker.launch(MediaPickerHelper.PHOTO_MIME_TYPES) },
                                        onError = { coverError = it },
                                    )
                                } else {
                                    MediaPickerHelper.safeLaunchPicker(
                                        action = { coverFilesPicker.launch(MediaPickerHelper.PHOTO_MIME_TYPES) },
                                        fallbackAction = { coverAllFilesPicker.launch("*/*") },
                                        onError = { coverError = it },
                                    )
                                }
                            },
                            border = BorderStroke(1.dp, if (coverError != null) CrimsonPrimary else NoirBorder),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("owner_music_pick_cover_button"),
                        ) {
                            Icon(Icons.Filled.Image, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = pickedCover?.let { "Cover: ${it.name} (${formatBytesLabel(it.sizeBytes)})" }
                                    ?: "Cover Gallery",
                                color = NoirTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                MediaPickerHelper.safeLaunchPicker(
                                    action = { coverFilesPicker.launch(MediaPickerHelper.PHOTO_MIME_TYPES) },
                                    fallbackAction = { coverAllFilesPicker.launch("*/*") },
                                    onError = { coverError = it },
                                )
                            },
                            border = BorderStroke(1.dp, NoirBorder),
                            modifier = Modifier.height(48.dp).testTag("owner_music_pick_cover_files_button"),
                        ) {
                            Text("Files", color = NoirTextSecondary, maxLines = 1)
                        }
                    }
                    coverError?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = CrimsonPrimary, modifier = Modifier.testTag("owner_music_cover_error"))
                    }

                    NoirInputField(
                        value = coverUrlInput,
                        onValueChange = { coverUrlInput = it },
                        labelText = "Or Cover Image HTTPS URL (optional)",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    NoirInputField(
                        value = licenseNote,
                        onValueChange = { licenseNote = it },
                        labelText = "License / Permission Note",
                        placeholderText = "e.g., Original recording / Written artist permission / CC-BY 4.0",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Mandatory copyright confirmation
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = copyrightConfirmed,
                            onCheckedChange = { copyrightConfirmed = it },
                            colors = CheckboxDefaults.colors(checkedColor = CrimsonPrimary),
                            modifier = Modifier.testTag("owner_music_copyright_checkbox"),
                        )
                        Text(
                            "I confirm I own or hold valid permission/license to upload and let creators use this audio.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirTextPrimary,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Visible in Music Library", style = MaterialTheme.typography.bodyMedium, color = NoirTextPrimary)
                        Switch(
                            checked = active,
                            onCheckedChange = { active = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = CrimsonPrimary),
                        )
                    }

                    if (isSaving) {
                        val p = saveProgress
                        if (p != null) {
                            LinearProgressIndicator(
                                progress = { p.coerceIn(0f, 1f) },
                                color = CrimsonPrimary,
                                trackColor = NoirSurface,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            LinearProgressIndicator(
                                color = CrimsonPrimary,
                                trackColor = NoirSurface,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (saveStage.isNotBlank()) {
                            Text(saveStage, style = MaterialTheme.typography.labelSmall, color = WarningAmber)
                        }
                    }

                    Button(
                        onClick = {
                            isSaving = true
                            saveStage = "Preparing…"
                            val dur = durationInput.toLongOrNull() ?: pickedAudio?.durationSec ?: 0L
                            val audioSource = pickedAudio?.uri ?: audioUrlInput.trim()
                            val coverSource = pickedCover?.uri ?: coverUrlInput.trim()
                            val onProg: (Float?, String) -> Unit = { p, s ->
                                saveProgress = p
                                saveStage = s
                            }
                            val target = editingTrack
                            if (target == null) {
                                vm.addMusicTrack(
                                    title = title,
                                    singer = singer,
                                    languageCode = languageCode,
                                    languageName = languageName,
                                    category = category,
                                    durationSec = dur,
                                    audioUriOrUrl = audioSource,
                                    audioMimeType = pickedAudio?.mimeType.orEmpty(),
                                    audioSizeBytes = pickedAudio?.sizeBytes ?: 0L,
                                    coverUriOrUrl = coverSource,
                                    coverMimeType = pickedCover?.mimeType.orEmpty(),
                                    coverSizeBytes = pickedCover?.sizeBytes ?: 0L,
                                    licenseNote = licenseNote,
                                    copyrightConfirmed = copyrightConfirmed,
                                    active = active,
                                    onProgress = onProg,
                                    context = context.applicationContext,
                                    onComplete = { ok, _ ->
                                        isSaving = false
                                        if (ok) resetForm()
                                    },
                                )
                            } else {
                                vm.updateMusicTrack(
                                    track = target,
                                    title = title,
                                    singer = singer,
                                    languageCode = languageCode,
                                    languageName = languageName,
                                    category = category,
                                    durationSec = dur,
                                    audioUriOrUrl = audioSource,
                                    audioMimeType = pickedAudio?.mimeType.orEmpty(),
                                    audioSizeBytes = pickedAudio?.sizeBytes ?: 0L,
                                    coverUriOrUrl = coverSource,
                                    coverMimeType = pickedCover?.mimeType.orEmpty(),
                                    coverSizeBytes = pickedCover?.sizeBytes ?: 0L,
                                    licenseNote = licenseNote,
                                    copyrightConfirmed = copyrightConfirmed,
                                    active = active,
                                    onProgress = onProg,
                                    context = context.applicationContext,
                                    onComplete = { ok, _ ->
                                        isSaving = false
                                        if (ok) resetForm()
                                    },
                                )
                            }
                        },
                        enabled = canSubmit,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("owner_music_save_button"),
                    ) {
                        Text(
                            when {
                                isSaving -> "Saving…"
                                editingTrack != null -> "Save Music Changes"
                                else -> "Add Song to Library"
                            },
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        // Honest Firebase Storage note
        item {
            Text(
                "Note: Audio files upload to /music_audio and covers to /music_covers in Firebase Storage. " +
                    "If the bucket or updated local storage.rules are not yet active, audio upload fails honestly without marking cloud-synced.",
                style = MaterialTheme.typography.labelSmall,
                color = NoirTextMuted,
            )
        }

        item {
            Text("Music Library Tracks (${tracks.size})", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
        }

        if (tracks.isEmpty()) {
            item {
                Surface(
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, NoirBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "No music tracks added yet. Use the form above to upload your first licensed or authorized song.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextMuted,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(tracks, key = { it.id }) { track ->
                val isActive = playback.activeTrackId == track.id
                val isPlaying = isActive && playback.isPlaying
                val isBuffering = isActive && playback.isBuffering
                Surface(
                    color = NoirSurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (track.active) NoirBorder else WarningAmber),
                    modifier = Modifier.fillMaxWidth().testTag("owner_music_row_${track.id}"),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(color = CrimsonSoft, shape = RoundedCornerShape(8.dp), modifier = Modifier.size(48.dp)) {
                                if (track.coverUrl.isNotBlank() && FirebaseStorageHelper.isRemoteHttpsUrl(track.coverUrl)) {
                                    AsyncImage(
                                        model = track.coverUrl,
                                        contentDescription = track.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)),
                                    )
                                } else {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.MusicNote, contentDescription = null, tint = CrimsonPrimary)
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary, maxLines = 1)
                                Text(
                                    "${track.singer} · ${track.languageName.ifBlank { track.languageCode }} · ${track.category}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NoirTextSecondary,
                                    maxLines = 1,
                                )
                                Text(
                                    buildString {
                                        append(if (track.durationSec > 0L) formatDurationSeconds(track.durationSec) else "0:00")
                                        append(" · ")
                                        append(if (track.storageSynced) "CLOUD SYNCED" else "URL/METADATA")
                                        if (!track.active) append(" · HIDDEN")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (track.storageSynced && track.active) SuccessGreen else WarningAmber,
                                )
                            }
                            Surface(
                                onClick = { player.togglePlayPause(track.id, track.audioUrl, track.durationSec) },
                                color = if (isPlaying) CrimsonPrimary else NoirSurface,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, CrimsonPrimary),
                                modifier = Modifier.size(48.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (isBuffering) {
                                        CircularProgressIndicator(color = NoirTextPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                    } else {
                                        Icon(
                                            if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = if (isPlaying) "Pause" else "Play",
                                            tint = NoirTextPrimary,
                                        )
                                    }
                                }
                            }
                        }

                        val errText = playback.error
                        if (isActive && !errText.isNullOrBlank()) {
                            Text(errText, style = MaterialTheme.typography.labelSmall, color = CrimsonPrimary)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedButton(
                                onClick = { loadForEdit(track) },
                                border = BorderStroke(1.dp, NoirBorder),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Edit")
                            }
                            OutlinedButton(
                                onClick = { vm.toggleMusicTrackActive(track, !track.active) },
                                border = BorderStroke(1.dp, if (track.active) WarningAmber else SuccessGreen),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Text(
                                    if (track.active) "Hide" else "Activate",
                                    color = if (track.active) WarningAmber else SuccessGreen,
                                )
                            }
                            IconButton(
                                onClick = { deleteTarget = track },
                                modifier = Modifier.testTag("owner_music_delete_${track.id}"),
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove song", tint = CrimsonPrimary)
                            }
                        }
                    }
                }
            }
        }
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = NoirSurfaceElevated,
            title = { Text("Remove Song?", color = CrimsonPrimary) },
            text = {
                Text(
                    "Remove \"${target.title}\" by ${target.singer} from MusicTracks" +
                        (if (target.audioStoragePath.isNotBlank()) " and Firebase Storage" else "") +
                        "? This action is logged to ControlAuditLog.",
                    color = NoirTextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        player.stop()
                        vm.deleteMusicTrack(target)
                        if (editingTrack?.id == target.id) resetForm()
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier.testTag("owner_music_confirm_delete"),
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel", color = NoirTextSecondary) }
            },
        )
    }
}
