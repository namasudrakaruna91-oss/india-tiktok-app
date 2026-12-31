package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.display.DisplayManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Size
import android.view.Display
import android.view.Surface
import android.view.TextureView
import android.widget.VideoView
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.util.CameraRecordingHelper
import com.example.ui.util.CameraRecordingPhase
import com.example.ui.util.MusicClipHelper
import com.example.ui.util.MusicPreviewPlayer
import com.example.ui.viewmodel.AppViewModel
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.abs

/**
 * Full-screen in-app camera video recorder using built-in Android Camera2 + MediaRecorder
 * (zero extra dependencies) supporting up to 3 minutes (180 seconds):
 * - Start, Pause, Resume, and Stop controls with MM:SS timer and progress bar.
 * - Automatic stop at 180 seconds (03:00).
 * - Synchronized music playback during recording and post-recording Preview.
 * - Post-recording Preview, Retake, and Next actions with independent Music & Original Volume controls.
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
    var phase by remember { mutableStateOf(CameraRecordingPhase.IDLE) }
    var recordSeconds by remember { mutableLongStateOf(0L) }
    var maxDurationReached by remember { mutableStateOf(false) }
    var accumulatedMs by remember { mutableLongStateOf(0L) }
    var segmentStartedAtMs by remember { mutableLongStateOf(0L) }
    var recordedFile by remember { mutableStateOf<File?>(null) }
    var recordedUri by remember { mutableStateOf<Uri?>(null) }
    var previewMediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var previewPlaying by remember { mutableStateOf(true) }

    var musicVolumePct by remember(selectedMusic?.id) {
        mutableIntStateOf(CameraRecordingHelper.clampVolumePct(selectedMusic?.musicVolumePct ?: 100))
    }
    var originalVolumePct by remember(selectedMusic?.id) {
        mutableIntStateOf(CameraRecordingHelper.clampVolumePct(selectedMusic?.originalAudioVolumePct ?: 100))
    }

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
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    var aecSessionActive by remember { mutableStateOf(false) }
    var previousAudioMode by remember { mutableIntStateOf(AudioManager.MODE_NORMAL) }
    var previousSpeakerphoneOn by remember { mutableStateOf(false) }

    val isRecordingOrPaused = phase == CameraRecordingPhase.RECORDING || phase == CameraRecordingPhase.PAUSED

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

    fun hasConnectedHeadset(): Boolean {
        val am = audioManager ?: return false
        return runCatching {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { dev ->
                when (dev.type) {
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                    AudioDeviceInfo.TYPE_USB_HEADSET,
                    AudioDeviceInfo.TYPE_USB_DEVICE,
                    -> true
                    else -> {
                        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            (dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                                dev.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)) ||
                            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                                dev.type == AudioDeviceInfo.TYPE_HEARING_AID)
                    }
                }
            }
        }.getOrDefault(false)
    }

    fun enterEchoCancellationMode(): Boolean {
        val am = audioManager ?: return false
        if (aecSessionActive) return true
        return runCatching {
            previousAudioMode = am.mode
            @Suppress("DEPRECATION")
            previousSpeakerphoneOn = am.isSpeakerphoneOn
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val speaker = am.availableCommunicationDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                }
                if (speaker != null) {
                    am.setCommunicationDevice(speaker)
                } else {
                    @Suppress("DEPRECATION")
                    am.isSpeakerphoneOn = true
                }
            } else {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = true
            }
            songPlayer.setEchoCancellationMode(true)
            aecSessionActive = true
            true
        }.getOrElse {
            songPlayer.setEchoCancellationMode(false)
            false
        }
    }

    fun restoreAudioMode() {
        songPlayer.setEchoCancellationMode(false)
        if (!aecSessionActive) return
        val am = audioManager
        aecSessionActive = false
        if (am != null) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    am.clearCommunicationDevice()
                }
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = previousSpeakerphoneOn
                am.mode = previousAudioMode
            }
        }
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

            val useAec = CameraRecordingHelper.shouldUseEchoCancellation(
                hasSelectedMusic = selectedMusic?.audioUrl?.isNotBlank() == true,
                hasHeadsetConnected = hasConnectedHeadset(),
            )
            val aecReady = if (useAec) {
                enterEchoCancellationMode()
            } else {
                restoreAudioMode()
                false
            }

            fun prepareRecorder(audioSource: Int): MediaRecorder {
                val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    MediaRecorder(context)
                } else {
                    @Suppress("DEPRECATION")
                    MediaRecorder()
                }
                try {
                    rec.apply {
                        setAudioSource(audioSource)
                        setVideoSource(MediaRecorder.VideoSource.SURFACE)
                        setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                        setOutputFile(outFile.absolutePath)
                        setVideoEncodingBitRate(5_000_000)
                        setVideoFrameRate(30)
                        setVideoSize(videoSize.width, videoSize.height)
                        setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                        setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                        setAudioEncodingBitRate(128_000)
                        setAudioSamplingRate(44_100)
                        setMaxDuration(CameraRecordingHelper.MAX_RECORDING_DURATION_MS.toInt())
                        setOrientationHint(computeOrientationHint(useFrontCamera, sensorOrientation))
                        setOnInfoListener { _, what, _ ->
                            if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                                // Safety fallback if hardware timer reaches 180s first
                                Handler(context.mainLooper).post {
                                    if (phase == CameraRecordingPhase.RECORDING || phase == CameraRecordingPhase.PAUSED) {
                                        recordSeconds = CameraRecordingHelper.MAX_RECORDING_DURATION_SEC
                                        maxDurationReached = true
                                    }
                                }
                            }
                        }
                        prepare()
                    }
                    return rec
                } catch (t: Throwable) {
                    runCatching { rec.reset() }
                    runCatching { rec.release() }
                    throw t
                }
            }

            val recorder = if (aecReady) {
                runCatching {
                    prepareRecorder(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                }.getOrElse {
                    // Fallback gracefully on devices whose OEM encoder rejects VOICE_COMMUNICATION
                    restoreAudioMode()
                    prepareRecorder(MediaRecorder.AudioSource.MIC)
                }
            } else {
                prepareRecorder(MediaRecorder.AudioSource.MIC)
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
                            accumulatedMs = 0L
                            segmentStartedAtMs = SystemClock.elapsedRealtime()
                            recordSeconds = 0L
                            maxDurationReached = false
                            phase = CameraRecordingPhase.RECORDING
                            val music = selectedMusic
                            if (music != null && music.audioUrl.isNotBlank()) {
                                val clipDurSec = MusicClipHelper.effectiveClipDurationSec(music)
                                songPlayer.setVolume(CameraRecordingHelper.volumePctToFloat(musicVolumePct))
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
                            phase = CameraRecordingPhase.IDLE
                            releaseRecorderQuietly()
                            songPlayer.stop()
                            restoreAudioMode()
                            cameraError = "Could not start recording: ${err.localizedMessage ?: "unknown error"}"
                            startPreviewSession(device, view)
                        }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        phase = CameraRecordingPhase.IDLE
                        releaseRecorderQuietly()
                        songPlayer.stop()
                        restoreAudioMode()
                        cameraError = "Could not configure video recorder. Try switching camera."
                        startPreviewSession(device, view)
                    }
                },
                cameraHandler,
            )
        }.onFailure { err ->
            phase = CameraRecordingPhase.IDLE
            releaseRecorderQuietly()
            songPlayer.stop()
            restoreAudioMode()
            cameraError = "Recording error: ${err.localizedMessage ?: "unable to start recorder"}"
        }
    }

    fun pauseRecording() {
        if (phase != CameraRecordingPhase.RECORDING) return
        val rec = mediaRecorder ?: return
        runCatching {
            rec.pause()
            accumulatedMs = CameraRecordingHelper.computeElapsedMs(
                accumulatedMs = accumulatedMs,
                segmentStartedAtMs = segmentStartedAtMs,
                nowMs = SystemClock.elapsedRealtime(),
                isPaused = false,
            )
            recordSeconds = (accumulatedMs / 1000L).coerceIn(0L, CameraRecordingHelper.MAX_RECORDING_DURATION_SEC)
            segmentStartedAtMs = 0L
            phase = CameraRecordingPhase.PAUSED
            songPlayer.pause()
        }.onFailure { err ->
            cameraError = "Pause not supported on this device: ${err.localizedMessage ?: "try Stop instead"}"
        }
    }

    fun resumeRecording() {
        if (phase != CameraRecordingPhase.PAUSED) return
        val rec = mediaRecorder ?: return
        runCatching {
            rec.resume()
            segmentStartedAtMs = SystemClock.elapsedRealtime()
            phase = CameraRecordingPhase.RECORDING
            if (selectedMusic != null) {
                songPlayer.resume()
            }
        }.onFailure { err ->
            cameraError = "Resume failed: ${err.localizedMessage ?: "please stop and try again"}"
        }
    }

    fun stopRecording(openPreview: Boolean) {
        if (phase != CameraRecordingPhase.RECORDING && phase != CameraRecordingPhase.PAUSED) return
        val wasPaused = phase == CameraRecordingPhase.PAUSED
        accumulatedMs = CameraRecordingHelper.computeElapsedMs(
            accumulatedMs = accumulatedMs,
            segmentStartedAtMs = segmentStartedAtMs,
            nowMs = SystemClock.elapsedRealtime(),
            isPaused = wasPaused,
        )
        recordSeconds = (accumulatedMs / 1000L).coerceIn(0L, CameraRecordingHelper.MAX_RECORDING_DURATION_SEC)
        segmentStartedAtMs = 0L
        songPlayer.stop()

        val file = currentOutputFile
        val hadError = runCatching {
            if (wasPaused) {
                runCatching { mediaRecorder?.resume() }
            }
            mediaRecorder?.stop()
        }.isFailure
        runCatching { mediaRecorder?.reset() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        currentOutputFile = null
        restoreAudioMode()

        if (openPreview && !hadError && file != null && file.exists() && file.length() > 0L) {
            runCatching {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                recordedFile = file
                recordedUri = uri
                previewPlaying = true
                phase = CameraRecordingPhase.PREVIEW
                closeCameraQuietly()
            }.onFailure { err ->
                phase = CameraRecordingPhase.IDLE
                cameraError = "Could not open recorded video: ${err.localizedMessage ?: "file error"}"
            }
        } else if (openPreview) {
            runCatching { file?.delete() }
            phase = CameraRecordingPhase.IDLE
            recordSeconds = 0L
            accumulatedMs = 0L
            cameraError = "Recording was too short. Please record for at least 1 second and try again."
            val device = cameraDevice
            val view = textureViewRef
            if (device != null && view != null) startPreviewSession(device, view)
        } else {
            runCatching { file?.delete() }
            phase = CameraRecordingPhase.IDLE
            recordSeconds = 0L
            accumulatedMs = 0L
        }
    }

    fun retakeRecording() {
        songPlayer.stop()
        restoreAudioMode()
        previewMediaPlayer = null
        runCatching { recordedFile?.delete() }
        recordedFile = null
        recordedUri = null
        recordSeconds = 0L
        maxDurationReached = false
        accumulatedMs = 0L
        segmentStartedAtMs = 0L
        phase = CameraRecordingPhase.IDLE
        reopenNonce += 1
    }

    LaunchedEffect(maxDurationReached) {
        if (maxDurationReached && (phase == CameraRecordingPhase.RECORDING || phase == CameraRecordingPhase.PAUSED)) {
            maxDurationReached = false
            stopRecording(openPreview = true)
        }
    }

    // Accurate MM:SS timer excluding paused intervals, with automatic stop at 180 seconds (3 minutes)
    LaunchedEffect(phase) {
        while (phase == CameraRecordingPhase.RECORDING) {
            val elapsedSec = CameraRecordingHelper.computeElapsedSec(
                accumulatedMs = accumulatedMs,
                segmentStartedAtMs = segmentStartedAtMs,
                nowMs = SystemClock.elapsedRealtime(),
                isPaused = false,
            )
            recordSeconds = elapsedSec
            if (CameraRecordingHelper.shouldAutoStop(elapsedSec)) {
                stopRecording(openPreview = true)
                break
            }
            delay(250L)
        }
    }

    // Sync selected music & independent volume sliders inside Preview mode
    LaunchedEffect(phase, previewPlaying, selectedMusic, musicVolumePct, originalVolumePct, previewMediaPlayer) {
        songPlayer.setVolume(CameraRecordingHelper.volumePctToFloat(musicVolumePct))
        val origVol = CameraRecordingHelper.volumePctToFloat(originalVolumePct)
        previewMediaPlayer?.let { mp ->
            runCatching { mp.setVolume(origVol, origVol) }
        }
        if (phase == CameraRecordingPhase.PREVIEW) {
            val music = selectedMusic
            if (previewPlaying && music != null && music.audioUrl.isNotBlank()) {
                val clipDurSec = MusicClipHelper.effectiveClipDurationSec(music)
                val st = songPlayer.state.value
                if (st.activeTrackId != music.id || (!st.isPlaying && !st.isBuffering && st.error == null)) {
                    songPlayer.play(
                        trackId = music.id,
                        audioUrl = music.audioUrl,
                        fallbackDurationSec = music.durationSec,
                        loop = true,
                        clipStartMs = music.clipStartSec.coerceAtLeast(0L) * 1000L,
                        clipDurationMs = clipDurSec * 1000L,
                    )
                }
            } else if (!previewPlaying) {
                songPlayer.pause()
            } else {
                songPlayer.stop()
            }
        }
    }

    LaunchedEffect(useFrontCamera, reopenNonce, textureViewRef, phase) {
        val view = textureViewRef
        if (phase == CameraRecordingPhase.IDLE && view != null && view.isAvailable) {
            openSelectedCamera(view)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            songPlayer.release()
            releaseRecorderQuietly()
            restoreAudioMode()
            closeCameraQuietly()
            runCatching { cameraThread.quitSafely() }
        }
    }

    BackHandler {
        when (phase) {
            CameraRecordingPhase.PREVIEW -> retakeRecording()
            CameraRecordingPhase.RECORDING, CameraRecordingPhase.PAUSED -> {
                stopRecording(openPreview = false)
                onClose()
            }
            CameraRecordingPhase.IDLE -> {
                songPlayer.stop()
                onClose()
            }
        }
    }

    val keepCameraScreenOn = phase == CameraRecordingPhase.RECORDING ||
        (phase == CameraRecordingPhase.PREVIEW && previewPlaying)
    com.example.ui.util.KeepScreenOnEffect(enabled = keepCameraScreenOn)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("in_app_camera_screen"),
    ) {
        val activePreviewUri = recordedUri
        if (phase == CameraRecordingPhase.PREVIEW && activePreviewUri != null) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { previewPlaying = !previewPlaying }
                    .testTag("camera_preview_video"),
                factory = { ctx ->
                    VideoView(ctx).apply {
                        keepScreenOn = previewPlaying
                        setVideoURI(activePreviewUri)
                        setOnPreparedListener { mp ->
                            previewMediaPlayer = mp
                            mp.isLooping = true
                            val vol = CameraRecordingHelper.volumePctToFloat(originalVolumePct)
                            runCatching { mp.setVolume(vol, vol) }
                            if (previewPlaying) start()
                        }
                        setOnCompletionListener { mp ->
                            if (previewPlaying) {
                                runCatching {
                                    mp.seekTo(0)
                                    mp.start()
                                }
                                if (selectedMusic != null) {
                                    runCatching { songPlayer.seekTo(songPlayer.state.value.clipStartMs) }
                                }
                            }
                        }
                    }
                },
                update = { view ->
                    view.keepScreenOn = previewPlaying
                    if (previewPlaying && !view.isPlaying) {
                        runCatching { view.start() }
                    } else if (!previewPlaying && view.isPlaying) {
                        runCatching { view.pause() }
                    }
                },
            )

            // Preview top bar: Close / Change Music / Remove Music
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    color = Color(0xAA09090A),
                    shape = CircleShape,
                    modifier = Modifier.size(48.dp),
                ) {
                    IconButton(
                        onClick = { retakeRecording() },
                        modifier = Modifier.testTag("camera_preview_back_button"),
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Back to camera", tint = NoirTextPrimary)
                    }
                }
                Surface(
                    onClick = {
                        songPlayer.pause()
                        previewPlaying = false
                        showMusicPicker = true
                    },
                    color = Color(0xCC09090A),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, if (selectedMusic != null) SuccessGreen else CrimsonPrimary),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("camera_preview_music_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Filled.MusicNote, contentDescription = null, tint = if (selectedMusic != null) SuccessGreen else CrimsonPrimary, modifier = Modifier.size(18.dp))
                        Text(
                            text = selectedMusic?.title?.take(22) ?: "Add / Change Music",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = NoirTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (selectedMusic != null) {
                    Surface(
                        color = Color(0xAA09090A),
                        shape = CircleShape,
                        modifier = Modifier.size(48.dp),
                    ) {
                        IconButton(
                            onClick = {
                                songPlayer.stop()
                                vm.clearSelectedMusicForUpload()
                            },
                            modifier = Modifier.testTag("camera_preview_remove_music_button"),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove music", tint = CrimsonPrimary)
                        }
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
            }

            // Preview bottom panel: volume sliders + Retake & Next
            Surface(
                color = NoirSurfaceElevated.copy(alpha = 0.92f),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                border = BorderStroke(1.dp, NoirBorder),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Preview (${CameraRecordingHelper.formatMmSs(recordSeconds)})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = NoirTextPrimary,
                        )
                        OutlinedButton(
                            onClick = { previewPlaying = !previewPlaying },
                            border = BorderStroke(1.dp, CrimsonPrimary),
                            modifier = Modifier.height(48.dp).testTag("camera_preview_toggle_play"),
                        ) {
                            Icon(
                                if (previewPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (previewPlaying) "Pause preview" else "Play preview",
                                tint = CrimsonPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (previewPlaying) "Pause" else "Play", color = CrimsonPrimary)
                        }
                    }

                    // Independent Original Video Audio Volume slider
                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Original Audio Volume", style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
                            Text("${originalVolumePct}%", style = MaterialTheme.typography.labelSmall, color = NoirTextPrimary)
                        }
                        Slider(
                            value = originalVolumePct.toFloat(),
                            onValueChange = { originalVolumePct = CameraRecordingHelper.clampVolumePct(it.toInt()) },
                            valueRange = 0f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = CrimsonPrimary,
                                activeTrackColor = CrimsonPrimary,
                                inactiveTrackColor = NoirBorder,
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("camera_preview_original_volume_slider"),
                        )
                    }

                    // Independent Music Volume slider
                    if (selectedMusic != null) {
                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Music Volume", style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
                                Text("${musicVolumePct}%", style = MaterialTheme.typography.labelSmall, color = SuccessGreen)
                            }
                            Slider(
                                value = musicVolumePct.toFloat(),
                                onValueChange = { musicVolumePct = CameraRecordingHelper.clampVolumePct(it.toInt()) },
                                valueRange = 0f..100f,
                                colors = SliderDefaults.colors(
                                    thumbColor = SuccessGreen,
                                    activeTrackColor = SuccessGreen,
                                    inactiveTrackColor = NoirBorder,
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("camera_preview_music_volume_slider"),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            onClick = { retakeRecording() },
                            border = BorderStroke(1.dp, NoirBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("camera_retake_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, tint = NoirTextPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retake", color = NoirTextPrimary)
                        }
                        Button(
                            onClick = {
                                songPlayer.stop()
                                val currentMusic = selectedMusic
                                if (currentMusic != null) {
                                    vm.selectMusicForUpload(
                                        currentMusic.copy(
                                            musicVolumePct = musicVolumePct,
                                            originalAudioVolumePct = originalVolumePct,
                                        )
                                    )
                                }
                                onVideoRecorded(activePreviewUri)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("camera_next_button"),
                        ) {
                            Text("Next")
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        } else {
            // Live Camera Preview Surface
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    TextureView(ctx).apply {
                        keepScreenOn = phase == CameraRecordingPhase.RECORDING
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
                update = { view ->
                    view.keepScreenOn = phase == CameraRecordingPhase.RECORDING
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
                                if (isRecordingOrPaused) stopRecording(openPreview = false)
                                songPlayer.stop()
                                onClose()
                            },
                            modifier = Modifier.testTag("camera_close_button"),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close camera", tint = NoirTextPrimary)
                        }
                    }

                    val music = selectedMusic
                    if (music == null) {
                        Surface(
                            onClick = {
                                if (!isRecordingOrPaused) showMusicPicker = true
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
                                Icon(Icons.Filled.MusicNote, contentDescription = null, tint = CrimsonPrimary, modifier = Modifier.size(18.dp))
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
                                Icon(Icons.Filled.MusicNote, contentDescription = "Selected song", tint = CrimsonPrimary, modifier = Modifier.size(16.dp))
                                Column(
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .clickable(enabled = !isRecordingOrPaused) { showMusicPicker = true },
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
                                    Text(
                                        text = if (music.singer.isNotBlank()) "${music.singer} · $clipLabel" else clipLabel,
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
                                    Icon(Icons.Filled.Close, contentDescription = "Remove selected song", tint = NoirTextPrimary, modifier = Modifier.size(18.dp))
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
                            enabled = !isRecordingOrPaused,
                            onClick = { useFrontCamera = !useFrontCamera },
                            modifier = Modifier.testTag("camera_flip_button"),
                        ) {
                            Icon(Icons.Filled.Cameraswitch, contentDescription = "Flip camera", tint = NoirTextPrimary)
                        }
                    }
                }

                // MM:SS Recording Timer + 3-minute progress bar
                if (isRecordingOrPaused) {
                    Surface(
                        color = if (phase == CameraRecordingPhase.PAUSED) WarningAmber else CrimsonPrimary,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.testTag("camera_recording_timer_badge"),
                    ) {
                        Text(
                            text = "${if (phase == CameraRecordingPhase.PAUSED) "PAUSED" else "REC"} · ${CameraRecordingHelper.formatMmSs(recordSeconds)} / ${CameraRecordingHelper.formatMmSs(CameraRecordingHelper.MAX_RECORDING_DURATION_SEC)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (phase == CameraRecordingPhase.PAUSED) NoirBackground else NoirTextPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                        )
                    }
                    LinearProgressIndicator(
                        progress = { CameraRecordingHelper.computeRecordingProgress(recordSeconds) },
                        color = CrimsonPrimary,
                        trackColor = Color(0x66FFFFFF),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(5.dp)
                            .testTag("camera_recording_progress"),
                    )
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

            // Bottom Controls: Start / Pause / Resume / Stop (max 03:00, auto-stops at 180s)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 28.dp, start = 16.dp, end = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    color = Color(0xAA09090A),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0x44FFFFFF)),
                    modifier = Modifier.testTag("camera_max_duration_badge"),
                ) {
                    val maxDurationLabel = CameraRecordingHelper.formatMmSs(CameraRecordingHelper.MAX_RECORDING_DURATION_SEC)
                    Text(
                        text = when (phase) {
                            CameraRecordingPhase.IDLE -> if (!cameraReady && cameraError == null) {
                                "Starting camera…"
                            } else {
                                "Record up to $maxDurationLabel (${CameraRecordingHelper.MAX_RECORDING_DURATION_SEC} seconds)"
                            }
                            CameraRecordingPhase.RECORDING -> "Recording · ${CameraRecordingHelper.formatMmSs(recordSeconds)} / $maxDurationLabel"
                            CameraRecordingPhase.PAUSED -> "Paused at ${CameraRecordingHelper.formatMmSs(recordSeconds)} · Resume or Stop"
                            CameraRecordingPhase.PREVIEW -> "Preview ready"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = NoirTextPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (phase == CameraRecordingPhase.IDLE) {
                    Surface(
                        onClick = { startRecording() },
                        color = CrimsonPrimary,
                        shape = CircleShape,
                        border = BorderStroke(4.dp, NoirTextPrimary),
                        modifier = Modifier
                            .size(76.dp)
                            .testTag("camera_record_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.FiberManualRecord,
                                contentDescription = "Start recording",
                                tint = NoirTextPrimary,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Pause / Resume button
                        Surface(
                            onClick = {
                                if (phase == CameraRecordingPhase.RECORDING) pauseRecording()
                                else resumeRecording()
                            },
                            color = if (phase == CameraRecordingPhase.PAUSED) SuccessGreen else NoirSurfaceElevated,
                            shape = CircleShape,
                            border = BorderStroke(2.dp, NoirTextPrimary),
                            modifier = Modifier
                                .size(60.dp)
                                .testTag(if (phase == CameraRecordingPhase.PAUSED) "camera_resume_button" else "camera_pause_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (phase == CameraRecordingPhase.PAUSED) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                    contentDescription = if (phase == CameraRecordingPhase.PAUSED) "Resume recording" else "Pause recording",
                                    tint = if (phase == CameraRecordingPhase.PAUSED) NoirBackground else NoirTextPrimary,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }

                        // Stop button
                        Surface(
                            onClick = { stopRecording(openPreview = true) },
                            color = CrimsonPrimary,
                            shape = CircleShape,
                            border = BorderStroke(4.dp, NoirTextPrimary),
                            modifier = Modifier
                                .size(76.dp)
                                .testTag("camera_stop_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Stop,
                                    contentDescription = "Stop recording",
                                    tint = NoirTextPrimary,
                                    modifier = Modifier.size(36.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showMusicPicker) {
            MusicPickerSheet(
                vm = vm,
                onDismiss = {
                    showMusicPicker = false
                    if (phase == CameraRecordingPhase.PREVIEW) previewPlaying = true
                },
                onSelectTrack = { track ->
                    vm.selectMusicForUpload(track)
                    musicVolumePct = CameraRecordingHelper.clampVolumePct(track.musicVolumePct)
                    originalVolumePct = CameraRecordingHelper.clampVolumePct(track.originalAudioVolumePct)
                    showMusicPicker = false
                    if (phase == CameraRecordingPhase.PREVIEW) previewPlaying = true
                },
            )
        }
    }
}
