package com.example.ui.util

data class VideoPlaybackTelemetry(
    val videoId: String = "",
    val caption: String = "",
    val videoUrl: String = "",
    val urlValid: Boolean = false,
    val isLoading: Boolean = false,
    val isPrepared: Boolean = false,
    val isPlaying: Boolean = false,
    val isPaused: Boolean = false,
    val errorMessage: String? = null,
    val uploadedThisSession: Boolean = false,
    val lastUploadStatus: String = "No upload in this session",
    val lastUpdatedAt: String = "Waiting for player…",
)
