package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import android.view.Surface
import android.view.TextureView
import android.view.WindowManager
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.NoirBackground
import com.example.ui.theme.NoirBorder
import com.example.ui.theme.NoirSurfaceElevated
import com.example.ui.theme.NoirTextPrimary
import com.example.ui.theme.NoirTextSecondary
import com.example.ui.util.MusicClipHelper
import com.example.ui.util.MusicPreviewPlayer
import com.example.ui.util.formatDurationSeconds
import com.example.ui.viewmodel.AppViewModel
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.abs

/**
 * Full-screen in-app camera video recorder using built-in Android Camera2 + MediaRecorder
 * (zero extra dependencies) with online Audius "Add Sound" support:
 * - Tap "Add Sound" at the top to search and pick an online song via Audius API.
 * - Selected song name appears at the top with a remove (X) button.
 * - When recording starts, the selected song plays out loud so the creator can dance to it.
 * - Recorded MP4 URI returns to UploadVideoScreen with the selected song attached.
 */
@SuppressLint("MissingPermission")
@Composable
fun InAppCameraRecorderScreen(
    vm: AppViewModel,
    onVideoRecorded: (Uri) -> Unit,
    onClose: () -> Unit,
    onFallbackToGallery: () -> Unit = onClose,
) {
    val context = LocalContext.current
    val selectedMusic by vm.selectedMusicForUpload.collectAsState()
    val scope = rememberCoroutineScope()
    val songPlayer = remember(context) { MusicPreviewPlayer(context.applicationContext, scope) }
    val songPlayback by songPlayer.state.collectAsState()

    var showMusicPicker by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var isRecording by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableLongStateOf(0L) }
    var selectedDurationLimitSec by remember { mutableLongStateOf(120L) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var cameraReady by remember { mutableStateOf(false) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var reopenNonce by remember { mutableIntStateOf(0) }

    var cameraDevice by remember { mutableStateOf<CameraDevice?>(null) }
    var captureSession by remember { mutableStateOf<CameraCaptureSession?>(null) }
    var mediaRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var currentOutputFile by remember { mutableStateOf<File?>(null) }
    var previewSize by remember { mutableStateOf(Size(1280, 720)) }
    var videoSize by remember { mutableStateOf(Size(1280, 720)) }
    var sensorOrientation by remember { mutableIntStateOf(90) }

    val cameraThread = remember {
        HandlerThread("KabrazoCameraThread").apply { start() }
    }
    val cameraHandler = remember(cameraThread) { Handler(cameraThread.looper) }

    val cameraManager = remember(context) {
        context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    }

    fun chooseOptimalSize(choices: Array<Size>?, targetW: Int = 1280, targetH: Int = 720): Size {
        if (choices.isNullOrEmpty()) return Size(targetW, targetH)
        val withinLimit = choices.filter { it.width <= 1920 && it.height <= 1080 }
        val pool = withinLimit.ifEmpty { choices.toList() }
        val targetArea = targetW * targetH
        return pool.minByOrNull { abs(it.width * it.height - targetArea) } ?: Size(targetW, targetH)
    }

    fun computeOrientationHint(frontFacing: Boolean, sensorDeg: Int): Int {
        val dm = context.getSystemService(DisplayManager::class.java)
        val rotation = dm?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        val displayDeg = when (rotation) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        return if (frontFacing) {
            (sensorDeg + displayDeg) % 360
        } else {
            (sensorDeg - displayDeg + 360) % 360
        }
    }

    fun releaseRecorderQuietly() {
        val rec = mediaRecorder
        mediaRecorder = null
        if (rec != null) {
            runCatching { rec.stop() }
            runCatching { rec.reset() }
            runCatching { rec.release() }
        }
    }

    fun closeCameraQuietly() {
        runCatching { captureSession?.close() }
        captureSession = null
        runCatching { cameraDevice?.close() }
        cameraDevice = null
        cameraReady = false
    }

    fun startPreviewSession(device: CameraDevice, view: TextureView) {
        val texture = view.surfaceTexture ?: return
        runCatching {
            texture.setDefaultBufferSize(previewSize.width, previewSize.height)
            val previewSurface = Surface(texture)
            val req = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(previewSurface)
                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
            }
            @Suppress("DEPRECATION")
            device.createCaptureSession(
                listOf(previewSurface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        if (cameraDevice !== device) return
                        captureSession = session
                        runCatching { session.setRepeatingRequest(req.build(), null, cameraHandler) }
                        cameraReady = true
                        cameraError = null
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        cameraReady = false
                        cameraError = "Could not start camera preview. Try flipping the camera or use Gallery."
                    }
                },
                cameraHandler,
            )
        }.onFailure { err ->
            cameraReady = false
            cameraError = err.localizedMessage ?: "Unable to start camera preview."
        }
    }

    fun openSelectedCamera(view: TextureView) {
        closeCameraQuietly()
        val mgr = cameraManager
        if (mgr == null) {
            cameraError = "Camera service is not available on this device."
            return
        }
        runCatching {
            val wantedLens = if (useFrontCamera) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK
            val ids = mgr.cameraIdList
            if (ids.isEmpty()) {
                cameraError = "No camera found on this device."
                return
            }
            val chosenId = ids.firstOrNull { id ->
                mgr.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == wantedLens
            } ?: ids.first()
            val chars = mgr.getCameraCharacteristics(chosenId)
            sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            previewSize = chooseOptimalSize(map?.getOutputSizes(SurfaceTexture::class.java))
            videoSize = chooseOptimalSize(map?.getOutputSizes(MediaRecorder::class.java))

            mgr.openCamera(
                chosenId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(device: CameraDevice) {
                        cameraDevice = device
                        startPreviewSession(device, view)
                    }

                    override fun onDisconnected(device: CameraDevice) {
                        device.close()
                        if (cameraDevice === device) cameraDevice = null
                        cameraReady = false
                    }

                    override fun onError(device: CameraDevice, error: Int) {
                        device.close()
                        if (cameraDevice === device) cameraDevice = null
                        cameraReady = false
                        cameraError = "Camera error (code $error). Try again or pick a video from Gallery."
                    }
                },
                cameraHandler,
            )
        }.onFailure { err ->
            cameraError = err.localizedMessage ?: "Failed to open camera."
        }
    }

    fun startRecording() {
        val device = cameraDevice
        val view = textureViewRef
        val texture = view?.surfaceTexture
        if (device == null || view == null || texture == null) {
            cameraError = "Camera is still starting up. Please wait a second."
            return
        }
        cameraError = null
        runCatching {
            captureSession?.close()
            captureSession = null

            val videoDir = File(context.cacheDir, "videos").apply { mkdirs() }
            val outFile = File(videoDir, "capture_${System.currentTimeMillis()}.mp4")
            currentOutputFile = outFile

            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setOutputFile(outFile.absolutePath)
                setVideoEncodingBitRate(6_000_000)
                setVideoFrameRate(30)
                setVideoSize(videoSize.width, videoSize.height)
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(128_000)
                setAudioSamplingRate(44_100)
                setOrientationHint(computeOrientationHint(useFrontCamera, sensorOrientation))
                prepare()
            }
            mediaRecorder = recorder

            texture.setDefaultBufferSize(previewSize.width, previewSize.height)
            val previewSurface = Surface(texture)
            val recordSurface = recorder.surface
            val req = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                addTarget(previewSurface)
                addTarget(recordSurface)
                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
            }
            @Suppress("DEPRECATION")
            device.createCaptureSession(
                listOf(previewSurface, recordSurface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        if (cameraDevice !== device) return
                        captureSession = session
                        runCatching {
                            session.setRepeatingRequest(req.build(), null, cameraHandler)
                            recorder.start()
                            isRecording = true
                            recordSeconds = 0L
                            // Play the selected online Audius song out loud while recording so the creator can dance to it.
                            val music = selectedMusic
                            if (music != null && music.audioUrl.isNotBlank()) {
                                val clipDurSec = MusicClipHelper.effectiveClipDurationSec(music)
                                songPlayer.play(
                                    trackId = music.id,
                                    audioUrl = music.audioUrl,
                                    fallbackDurationSec = music.durationSec,
                                    loop = true,
                                    clipStartMs = music.clipStartSec.coerceAtLeast(0L) * 1000L,
                                    clipDurationMs = clipDurSec * 1000L,
                                )
                            }
                        }.onFailure { err ->
                            isRecording = false
                            releaseRecorderQuietly()
                            songPlayer.stop()
                            cameraError = "Could not start recording: ${err.localizedMessage ?: "unknown error"}"
                            startPreviewSession(device, view)
                        }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        isRecording = false
                        releaseRecorderQuietly()
                        songPlayer.stop()
                        cameraError = "Could not configure video recorder. Try switching camera."
                        startPreviewSession(device, view)
                    }
                },
                cameraHandler,
            )
        }.onFailure { err ->
            isRecording = false
            releaseRecorderQuietly()
            songPlayer.stop()
            cameraError = "Recording error: ${err.localizedMessage ?: "unable to start recorder"}"
        }
    }

    fun stopRecording(deliverResult: Boolean) {
        if (!isRecording) return
        isRecording = false
        songPlayer.stop()
        val file = currentOutputFile
        val hadError = runCatching {
            mediaRecorder?.stop()
        }.isFailure
        runCatching { mediaRecorder?.reset() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        currentOutputFile = null

        if (deliverResult && !hadError && file != null && file.exists() && file.length() > 0L) {
            runCatching {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                onVideoRecorded(uri)
            }.onFailure { err ->
                cameraError = "Could not open recorded video: ${err.localizedMessage ?: "file error"}"
            }
        } else if (deliverResult) {
            runCatching { file?.delete() }
            cameraError = "Recording was too short. Hold/record for at least 1 second and try again."
            val device = cameraDevice
            val view = textureViewRef
            if (device != null && view != null) startPreviewSession(device, view)
        } else {
            runCatching { file?.delete() }
        }
    }

    LaunchedEffect(isRecording, selectedDurationLimitSec) {
        while (isRecording) {
            delay(1000L)
            recordSeconds += 1L
            if (recordSeconds >= selectedDurationLimitSec) {
                stopRecording(deliverResult = true)
                break
            }
        }
    }

    LaunchedEffect(useFrontCamera, reopenNonce, textureViewRef) {
        val view = textureViewRef
        if (view != null && view.isAvailable && !isRecording) {
            openSelectedCamera(view)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            songPlayer.release()
            releaseRecorderQuietly()
            closeCameraQuietly()
            runCatching { cameraThread.quitSafely() }
        }
    }

    BackHandler {
        if (isRecording) stopRecording(deliverResult = false)
        songPlayer.stop()
        onClose()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("in_app_camera_screen"),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).apply {
                    textureViewRef = this
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                            openSelectedCamera(this@apply)
                        }

                        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit
                        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                            closeCameraQuietly()
                            return true
                        }

                        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                    }
                }
            },
        )

        // Top controls: Close | Add Sound / Selected Song + X | Flip Camera
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    color = Color(0x8809090A),
                    shape = CircleShape,
                    modifier = Modifier.size(48.dp),
                ) {
                    IconButton(
                        onClick = {
                            if (isRecording) stopRecording(deliverResult = false)
                            songPlayer.stop()
                            onClose()
                        },
                        modifier = Modifier.testTag("camera_close_button"),
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close camera", tint = NoirTextPrimary)
                    }
                }

                // Add Sound button or selected song pill with remove (X) button
                val music = selectedMusic
                if (music == null) {
                    Surface(
                        onClick = {
                            if (!isRecording) showMusicPicker = true
                        },
                        color = Color(0xCC09090A),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, Color(0x66FFFFFF)),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("camera_add_sound_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = CrimsonPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Add Sound",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = NoirTextPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                } else {
                    Surface(
                        color = Color(0xCC09090A),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, CrimsonPrimary),
                        modifier = Modifier
                            .height(48.dp)
                            .weight(1f, fill = false)
                            .padding(horizontal = 8.dp)
                            .testTag("camera_selected_sound_pill"),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = "Selected song",
                                tint = CrimsonPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .clickable(enabled = !isRecording) { showMusicPicker = true },
                            ) {
                                Text(
                                    text = music.title,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = NoirTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val clipLabel = MusicClipHelper.formatClipBadge(
                                    startSec = music.clipStartSec,
                                    durationSec = MusicClipHelper.effectiveClipDurationSec(music),
                                )
                                val subtitle = if (music.singer.isNotBlank()) "${music.singer} · $clipLabel" else clipLabel
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NoirTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = {
                                    songPlayer.stop()
                                    vm.clearSelectedMusicForUpload()
                                },
                                modifier = Modifier.testTag("camera_remove_sound_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove selected song",
                                    tint = NoirTextPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                Surface(
                    color = Color(0x8809090A),
                    shape = CircleShape,
                    modifier = Modifier.size(48.dp),
                ) {
                    IconButton(
                        enabled = !isRecording,
                        onClick = { useFrontCamera = !useFrontCamera },
                        modifier = Modifier.testTag("camera_flip_button"),
                    ) {
                        Icon(Icons.Filled.Cameraswitch, contentDescription = "Flip camera", tint = NoirTextPrimary)
                    }
                }
            }

            if (isRecording) {
                Surface(
                    color = CrimsonPrimary,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(
                        text = "REC · ${formatDurationSeconds(recordSeconds)} / ${formatDurationSeconds(selectedDurationLimitSec)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = NoirTextPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }

            val audioErr = songPlayback.error
            if (!audioErr.isNullOrBlank()) {
                Surface(
                    color = Color(0xCC09090A),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CrimsonPrimary),
                ) {
                    Text(
                        text = "Song playback: $audioErr",
                        style = MaterialTheme.typography.labelSmall,
                        color = NoirTextPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        // Graceful error state when camera is unavailable
        val errMsg = cameraError
        if (!errMsg.isNullOrBlank()) {
            Surface(
                color = NoirSurfaceElevated.copy(alpha = 0.94f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, NoirBorder),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.VideocamOff, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(34.dp))
                    Text(errMsg, style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                cameraError = null
                                reopenNonce += 1
                            },
                            border = BorderStroke(1.dp, CrimsonPrimary),
                            modifier = Modifier.height(48.dp),
                        ) { Text("Retry", color = CrimsonPrimary) }
                        Button(
                            onClick = {
                                songPlayer.stop()
                                onFallbackToGallery()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                            modifier = Modifier.height(48.dp),
                        ) { Text("Use Gallery") }
                    }
                }
            }
        }

        // Bottom record / stop control
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!isRecording) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.testTag("camera_duration_selector"),
                ) {
                    MusicClipHelper.CLIP_DURATION_OPTIONS_SEC.forEach { limitSec ->
                        val selected = selectedDurationLimitSec == limitSec
                        Surface(
                            onClick = { selectedDurationLimitSec = limitSec },
                            color = if (selected) CrimsonPrimary else Color(0xAA09090A),
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, if (selected) CrimsonPrimary else Color(0x66FFFFFF)),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("camera_duration_$limitSec"),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp),
                            ) {
                                Text(
                                    text = "${limitSec}s",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = NoirTextPrimary,
                                )
                            }
                        }
                    }
                }
            }
            Text(
                text = when {
                    isRecording && selectedMusic != null -> "Recording with \"${selectedMusic?.title.orEmpty()}\" playing…"
                    isRecording -> "Tap Stop to finish"
                    !cameraReady && cameraError == null -> "Starting camera…"
                    selectedMusic != null -> "Tap Record (up to ${selectedDurationLimitSec}s) · \"${selectedMusic?.title.orEmpty()}\""
                    else -> "Tap Record (up to ${selectedDurationLimitSec}s)"
                },
                style = MaterialTheme.typography.labelMedium,
                color = NoirTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Surface(
                onClick = {
                    if (isRecording) stopRecording(deliverResult = true)
                    else startRecording()
                },
                color = if (isRecording) NoirSurfaceElevated else CrimsonPrimary,
                shape = CircleShape,
                border = BorderStroke(4.dp, NoirTextPrimary),
                modifier = Modifier
                    .size(76.dp)
                    .testTag("camera_record_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isRecording) {
                        Icon(
                            imageVector = Icons.Filled.Stop,
                            contentDescription = "Stop recording",
                            tint = CrimsonPrimary,
                            modifier = Modifier.size(36.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.FiberManualRecord,
                            contentDescription = "Start recording",
                            tint = NoirTextPrimary,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
            }
        }

        if (showMusicPicker) {
            MusicPickerSheet(
                vm = vm,
                onDismiss = { showMusicPicker = false },
                onSelectTrack = { track ->
                    vm.selectMusicForUpload(track)
                    showMusicPicker = false
                },
            )
        }
    }
}
