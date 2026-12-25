package com.example.ui.screens.owner

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AdRecord
import com.example.data.OwnerMediaRecord
import com.example.data.OwnerSystemPolicies
import com.example.ui.screens.NoirInputField
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.CrimsonSoft
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.NoirBackground
import com.example.ui.theme.NoirBorder
import com.example.ui.theme.NoirSurfaceElevated
import com.example.ui.theme.NoirTextMuted
import com.example.ui.theme.NoirTextPrimary
import com.example.ui.theme.NoirTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.util.MediaPickerHelper
import com.example.ui.util.ResolvedMediaMeta
import com.example.ui.viewmodel.AppViewModel

private fun formatFileSize(bytes: Long): String = MediaPickerHelper.formatFileSizeLabel(bytes)

@Composable
fun OwnerMediaUploadTab(vm: AppViewModel) {
    val context = LocalContext.current
    val mediaList by vm.ownerMedia.collectAsState()
    val activeItems = remember(mediaList) { mediaList.filterNot { it.deleted } }

    var selectedType by remember { mutableStateOf("ad_video") }
    var pickedMeta by remember { mutableStateOf<ResolvedMediaMeta?>(null) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var uploadProgress by remember { mutableFloatStateOf(0f) }
    var isUploading by remember { mutableStateOf(false) }
    var lastResultMsg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var editTarget by remember { mutableStateOf<OwnerMediaRecord?>(null) }
    var editTitle by remember { mutableStateOf("") }
    var editDesc by remember { mutableStateOf("") }
    var editActive by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    fun acceptOwnerPickedUri(uri: Uri, fallbackMime: String, source: String) {
        val appContext = context.applicationContext
        validationError = null
        lastResultMsg = null
        scope.launch {
            try {
                val meta = MediaPickerHelper.queryResolvedMediaMetaAsync(
                    context = appContext,
                    uri = uri,
                    fallbackMime = fallbackMime,
                    sourceLabel = source,
                    readDuration = fallbackMime.startsWith("video/"),
                )
                val check = OwnerSystemPolicies.validateOwnerMediaFile(meta.fileName, meta.mimeType, meta.sizeBytes)
                pickedMeta = meta
                if (check.isFailure) {
                    validationError = check.exceptionOrNull()?.message
                } else {
                    validationError = null
                    if (title.isBlank()) title = meta.fileName.substringBeforeLast('.')
                }
                lastResultMsg = null
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                validationError = MediaPickerHelper.formatUploadThrowable(t, "Unable to read the selected file.")
            }
        }
    }

    // Zero-permission Android Photo Picker with SAF OpenDocument / GetContent fallbacks
    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val fallback = if (selectedType == "image" || selectedType == "banner") "image/jpeg" else "video/mp4"
            acceptOwnerPickedUri(uri, fallback, "Gallery")
        }
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val fallback = if (selectedType == "image" || selectedType == "banner") "image/jpeg" else "video/mp4"
            acceptOwnerPickedUri(uri, fallback, "Files")
        }
    }

    val allFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val fallback = if (selectedType == "image" || selectedType == "banner") "image/jpeg" else "video/mp4"
            acceptOwnerPickedUri(uri, fallback, "All Files")
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Owner Video & Media Upload", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Surface(color = CrimsonSoft, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(
                    "Owner-only upload tool for Ad Videos, Promo Videos, Images, and Banners. All uploaded items default to INACTIVE until manually activated.\n\nHonest Storage Status: File metadata & local preview URI are saved in Firestore (OwnerMedia). Cross-device cloud video/image binary hosting requires enabling Firebase Storage in Firebase Console + storage.rules.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextPrimary,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        item {
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, NoirBorder),
                modifier = Modifier.fillMaxWidth().testTag("owner_media_upload_card"),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("1. Select Media Category", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "ad_video" to "Ad Video",
                            "promo_video" to "Promo Video",
                            "image" to "Image",
                            "banner" to "Banner",
                            "other" to "Other",
                        ).forEach { (key, label) ->
                            val sel = selectedType == key
                            Surface(
                                onClick = { selectedType = key },
                                color = if (sel) CrimsonPrimary else NoirBackground,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (sel) CrimsonPrimary else NoirBorder),
                                modifier = Modifier.height(48.dp).testTag("owner_media_type_$key"),
                            ) {
                                Text(label, color = if (sel) NoirTextPrimary else NoirTextSecondary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp))
                            }
                        }
                    }

                    Text("2. Pick File (Max 100 MB video / 10 MB image)", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                if (MediaPickerHelper.isSystemPhotoPickerAvailable(context)) {
                                    MediaPickerHelper.safeLaunchPicker(
                                        action = { pickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                                        fallbackAction = { openDocLauncher.launch(MediaPickerHelper.VIDEO_MIME_TYPES) },
                                        onError = { validationError = it },
                                    )
                                } else {
                                    MediaPickerHelper.safeLaunchPicker(
                                        action = { openDocLauncher.launch(MediaPickerHelper.VIDEO_MIME_TYPES) },
                                        fallbackAction = { allFilesLauncher.launch("*/*") },
                                        onError = { validationError = it },
                                    )
                                }
                            },
                            border = BorderStroke(1.dp, CrimsonPrimary),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("owner_pick_video_button"),
                        ) {
                            Text("Select Video", color = CrimsonPrimary, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                if (MediaPickerHelper.isSystemPhotoPickerAvailable(context)) {
                                    MediaPickerHelper.safeLaunchPicker(
                                        action = { pickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                        fallbackAction = { openDocLauncher.launch(MediaPickerHelper.PHOTO_MIME_TYPES) },
                                        onError = { validationError = it },
                                    )
                                } else {
                                    MediaPickerHelper.safeLaunchPicker(
                                        action = { openDocLauncher.launch(MediaPickerHelper.PHOTO_MIME_TYPES) },
                                        fallbackAction = { allFilesLauncher.launch("*/*") },
                                        onError = { validationError = it },
                                    )
                                }
                            },
                            border = BorderStroke(1.dp, InfoBlue),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("owner_pick_image_button"),
                        ) {
                            Text("Select Image", color = InfoBlue, maxLines = 1)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                MediaPickerHelper.safeLaunchPicker(
                                    action = { openDocLauncher.launch(MediaPickerHelper.VIDEO_MIME_TYPES) },
                                    fallbackAction = { allFilesLauncher.launch("*/*") },
                                    onError = { validationError = it },
                                )
                            },
                            border = BorderStroke(1.dp, NoirBorder),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("owner_pick_video_files_button"),
                        ) { Text("Video Files", color = NoirTextSecondary, maxLines = 1) }
                        OutlinedButton(
                            onClick = {
                                MediaPickerHelper.safeLaunchPicker(
                                    action = { openDocLauncher.launch(MediaPickerHelper.PHOTO_MIME_TYPES) },
                                    fallbackAction = { allFilesLauncher.launch("*/*") },
                                    onError = { validationError = it },
                                )
                            },
                            border = BorderStroke(1.dp, NoirBorder),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("owner_pick_image_files_button"),
                        ) { Text("Image Files", color = NoirTextSecondary, maxLines = 1) }
                        OutlinedButton(
                            onClick = {
                                MediaPickerHelper.safeLaunchPicker(
                                    action = { allFilesLauncher.launch("*/*") },
                                    onError = { validationError = it },
                                )
                            },
                            border = BorderStroke(1.dp, NoirBorder),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("owner_pick_all_files_button"),
                        ) { Text("All Files", color = NoirTextSecondary, maxLines = 1) }
                    }
                    Text(MediaPickerHelper.PICKER_HELP_HINT, style = MaterialTheme.typography.labelSmall, color = WarningAmber)

                    pickedMeta?.let { meta ->
                        Surface(
                            color = NoirBackground,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (validationError == null) SuccessGreen else CrimsonPrimary),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Preview Ready: ${meta.fileName}", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                                Text("Type: ${meta.mimeType} · Size: ${formatFileSize(meta.sizeBytes)}", style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
                            }
                        }
                    }

                    validationError?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = CrimsonPrimary, modifier = Modifier.testTag("owner_media_validation_error"))
                    }

                    NoirInputField(title, { title = it }, labelText = "Title", singleLine = true, modifier = Modifier.fillMaxWidth().testTag("owner_media_title_input"))
                    NoirInputField(description, { description = it }, labelText = "Description (optional)", minLines = 2, modifier = Modifier.fillMaxWidth())

                    if (isUploading) {
                        LinearProgressIndicator(
                            progress = { uploadProgress },
                            color = CrimsonPrimary,
                            trackColor = NoirBorder,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text("Saving Owner media record… ${(uploadProgress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = WarningAmber)
                    }

                    lastResultMsg?.let { (ok, msg) ->
                        Surface(color = (if (ok) SuccessGreen else CrimsonPrimary).copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(msg, style = MaterialTheme.typography.bodySmall, color = if (ok) SuccessGreen else CrimsonPrimary, modifier = Modifier.padding(10.dp))
                        }
                    }

                    Button(
                        onClick = {
                            val meta = pickedMeta
                            if (meta == null) {
                                validationError = "Select a video or image file first."
                                return@Button
                            }
                            val check = OwnerSystemPolicies.validateOwnerMediaFile(meta.fileName, meta.mimeType, meta.sizeBytes)
                            if (check.isFailure) {
                                validationError = check.exceptionOrNull()?.message
                                return@Button
                            }
                            isUploading = true
                            uploadProgress = 0.05f
                            vm.uploadOwnerMedia(
                                fileName = meta.fileName,
                                mediaType = selectedType,
                                mimeType = meta.mimeType,
                                sizeBytes = meta.sizeBytes,
                                localUriHint = meta.uri.toString(),
                                title = title,
                                description = description,
                                onProgress = { pct -> uploadProgress = pct.coerceIn(0f, 1f) },
                                context = context.applicationContext,
                            ) { ok, info, synced ->
                                uploadProgress = if (ok) 1f else 0f
                                isUploading = false
                                lastResultMsg = ok to if (ok) {
                                    val mode = if (synced) "CLOUD SYNCED" else "LOCAL METADATA ONLY (enable Storage bucket)"
                                    "Saved (ID: $info) · $mode · Status: INACTIVE."
                                } else {
                                    "Upload failed: $info"
                                }
                                if (ok) {
                                    pickedMeta = null
                                    title = ""
                                    description = ""
                                    validationError = null
                                }
                            }
                        },
                        enabled = vm.isVerifiedOwner && !isUploading,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_media_save_button"),
                    ) {
                        Icon(Icons.Filled.CloudUpload, contentDescription = "Save Owner Media", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Save Owner Media Record", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Text("Uploaded Owner Media (${activeItems.size})", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
        }
        if (activeItems.isEmpty()) {
            item { Text("No Owner media uploaded yet.", style = MaterialTheme.typography.bodySmall, color = NoirTextMuted) }
        } else {
            items(activeItems, key = { it.id }) { m ->
                Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.title.ifBlank { m.fileName }, style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                                Text("${m.mediaType.uppercase()} · ${formatFileSize(m.sizeBytes)} · ${if (m.active) "ACTIVE" else "INACTIVE"}", style = MaterialTheme.typography.labelSmall, color = if (m.active) SuccessGreen else WarningAmber)
                            }
                            Switch(
                                checked = m.active,
                                enabled = vm.isVerifiedOwner,
                                onCheckedChange = { vm.updateOwnerMediaDetails(m, m.title, m.description, it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = CrimsonPrimary),
                            )
                        }
                        if (m.description.isNotBlank()) Text(m.description, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                        Text(
                            text = "File: ${m.fileName} · ${if (m.storageSynced) "CLOUD SYNCED" else "LOCAL ONLY"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (m.storageSynced) SuccessGreen else NoirTextMuted,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    editTarget = m
                                    editTitle = m.title
                                    editDesc = m.description
                                    editActive = m.active
                                },
                                border = BorderStroke(1.dp, InfoBlue),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit details", tint = InfoBlue, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Edit", color = InfoBlue)
                            }
                            OutlinedButton(
                                onClick = { vm.softDeleteOwnerMedia(m) },
                                border = BorderStroke(1.dp, CrimsonPrimary),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Move to deleted", tint = CrimsonPrimary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Soft Delete", color = CrimsonPrimary)
                            }
                        }
                    }
                }
            }
        }
    }

    editTarget?.let { m ->
        AlertDialog(
            onDismissRequest = { editTarget = null },
            containerColor = NoirSurfaceElevated,
            title = { Text("Edit Media Details", color = NoirTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NoirInputField(editTitle, { editTitle = it }, labelText = "Title", singleLine = true, modifier = Modifier.fillMaxWidth())
                    NoirInputField(editDesc, { editDesc = it }, labelText = "Description", minLines = 2, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Active", color = NoirTextPrimary)
                        Switch(checked = editActive, onCheckedChange = { editActive = it }, colors = SwitchDefaults.colors(checkedTrackColor = CrimsonPrimary))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.updateOwnerMediaDetails(m, editTitle, editDesc, editActive)
                        editTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                ) { Text("Save Changes") }
            },
            dismissButton = { TextButton(onClick = { editTarget = null }) { Text("Cancel", color = NoirTextSecondary) } },
        )
    }
}

@Composable
fun OwnerDeleteSystemTab(vm: AppViewModel) {
    val mediaList by vm.ownerMedia.collectAsState()
    val ads by vm.ownerAds.collectAsState()
    val deleteLogs by vm.ownerDeleteLogs.collectAsState()

    val deletedMedia = remember(mediaList) { mediaList.filter { it.deleted } }
    val activeMedia = remember(mediaList) { mediaList.filterNot { it.deleted } }
    val deletedAds = remember(ads) { ads.filter { it.deleted } }

    var confirmSoftDeleteMedia by remember { mutableStateOf<OwnerMediaRecord?>(null) }
    var confirmPermDeleteMedia by remember { mutableStateOf<OwnerMediaRecord?>(null) }
    var confirmRestoreAd by remember { mutableStateOf<AdRecord?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Owner Delete & Recovery System", style = MaterialTheme.typography.headlineMedium, color = NoirTextPrimary)
            Surface(color = CrimsonSoft, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(
                    "Safely manages Owner-uploaded ads, promo videos, images, banners, and expired campaigns. Soft-delete keeps items recoverable. Normal User videos, posts, and accounts are NEVER affected by this media tool.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextPrimary,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        // Recoverable Soft-Deleted Media
        item {
            Text("Recoverable Deleted Media (${deletedMedia.size})", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
        }
        if (deletedMedia.isEmpty()) {
            item { Text("No soft-deleted media in recovery bin.", style = MaterialTheme.typography.bodySmall, color = NoirTextMuted) }
        } else {
            items(deletedMedia, key = { "del_m_${it.id}" }) { m ->
                Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.6f)), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(m.title.ifBlank { m.fileName }, style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                        Text("${m.mediaType.uppercase()} · Soft-deleted ${m.deletedAt}", style = MaterialTheme.typography.labelSmall, color = WarningAmber)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { vm.restoreOwnerMedia(m) },
                                enabled = vm.isVerifiedOwner,
                                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Icon(Icons.Filled.Restore, contentDescription = "Restore media", tint = NoirBackground, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Recover", color = NoirBackground)
                            }
                            OutlinedButton(
                                onClick = { confirmPermDeleteMedia = m },
                                enabled = vm.isVerifiedOwner,
                                border = BorderStroke(1.dp, CrimsonPrimary),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Text("Permanent Delete", color = CrimsonPrimary)
                            }
                        }
                    }
                }
            }
        }

        // Recoverable Deleted Campaigns
        if (deletedAds.isNotEmpty()) {
            item {
                Text("Deleted Ad Campaigns (${deletedAds.size})", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
            }
            items(deletedAds, key = { "del_ad_${it.id}" }) { ad ->
                Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.6f)), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ad.title, style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                            Text("Campaign removed (recoverable)", style = MaterialTheme.typography.labelSmall, color = WarningAmber)
                        }
                        Button(
                            onClick = { confirmRestoreAd = ad },
                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                            modifier = Modifier.height(48.dp),
                        ) { Text("Restore", color = NoirBackground) }
                    }
                }
            }
        }

        // Active Owner Media (quick delete)
        item {
            Text("Active Owner Media (${activeMedia.size})", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
        }
        items(activeMedia, key = { "act_m_${it.id}" }) { m ->
            Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(m.title.ifBlank { m.fileName }, style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                        Text("${m.mediaType.uppercase()} · ${m.fileName}", style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
                    }
                    OutlinedButton(
                        onClick = { confirmSoftDeleteMedia = m },
                        border = BorderStroke(1.dp, CrimsonPrimary),
                        modifier = Modifier.height(48.dp),
                    ) { Text("Delete", color = CrimsonPrimary) }
                }
            }
        }

        // Immutable Owner Delete History
        item {
            Text("Delete & Recovery History (${deleteLogs.size})", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
        }
        if (deleteLogs.isEmpty()) {
            item { Text("No delete or recovery actions recorded yet.", style = MaterialTheme.typography.bodySmall, color = NoirTextMuted) }
        } else {
            items(deleteLogs, key = { it.id }) { log ->
                Surface(color = NoirSurfaceElevated, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, NoirBorder), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${log.fileName} · ${log.actionLabel.uppercase()}", style = MaterialTheme.typography.titleSmall, color = if (log.actionLabel == "restored") SuccessGreen else CrimsonPrimary)
                        Text("Type: ${log.targetType} · Date: ${log.dateLabel}", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                        Text("Owner Action by: ${log.actorEmail}", style = MaterialTheme.typography.labelSmall, color = NoirTextMuted)
                    }
                }
            }
        }
    }

    confirmSoftDeleteMedia?.let { m ->
        AlertDialog(
            onDismissRequest = { confirmSoftDeleteMedia = null },
            containerColor = NoirSurfaceElevated,
            title = { Text("Move Media to Recovery Bin?", color = NoirTextPrimary) },
            text = { Text("Soft-delete '${m.fileName}'? It will be deactivated and logged in OwnerDeleteLogs, and can be recovered anytime.", color = NoirTextSecondary) },
            confirmButton = {
                Button(
                    onClick = { vm.softDeleteOwnerMedia(m); confirmSoftDeleteMedia = null },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                ) { Text("Confirm Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmSoftDeleteMedia = null }) { Text("Cancel", color = NoirTextSecondary) } },
        )
    }

    confirmPermDeleteMedia?.let { m ->
        AlertDialog(
            onDismissRequest = { confirmPermDeleteMedia = null },
            containerColor = NoirSurfaceElevated,
            title = { Text("Permanently Delete Media?", color = CrimsonPrimary) },
            text = { Text("Remove '${m.fileName}' permanently from OwnerMedia? This cannot be undone and is recorded immutably in OwnerDeleteLogs.", color = NoirTextSecondary) },
            confirmButton = {
                Button(
                    onClick = { vm.permanentlyDeleteOwnerMedia(m); confirmPermDeleteMedia = null },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                ) { Text("Delete Forever") }
            },
            dismissButton = { TextButton(onClick = { confirmPermDeleteMedia = null }) { Text("Cancel", color = NoirTextSecondary) } },
        )
    }

    confirmRestoreAd?.let { ad ->
        AlertDialog(
            onDismissRequest = { confirmRestoreAd = null },
            containerColor = NoirSurfaceElevated,
            title = { Text("Restore Campaign?", color = NoirTextPrimary) },
            text = { Text("Restore '${ad.title}' as PAUSED so it won't auto-run?", color = NoirTextSecondary) },
            confirmButton = {
                Button(
                    onClick = { vm.restoreAdCampaign(ad); confirmRestoreAd = null },
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                ) { Text("Restore", color = NoirBackground) }
            },
            dismissButton = { TextButton(onClick = { confirmRestoreAd = null }) { Text("Cancel", color = NoirTextSecondary) } },
        )
    }
}
