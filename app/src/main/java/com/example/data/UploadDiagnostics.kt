package com.example.data

import com.example.ui.util.VideoTooBigException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.storage.StorageException

enum class UploadStepStatus {
    PENDING,
    RUNNING,
    PASS,
    FAIL,
}

data class UploadStepEntry(
    val stepNumber: Int,
    val title: String,
    val status: UploadStepStatus = UploadStepStatus.PENDING,
    val detail: String = "Waiting…",
)

data class UploadStepLog(
    val step1Auth: UploadStepEntry = UploadStepEntry(1, "User logged in?"),
    val step2FileRead: UploadStepEntry = UploadStepEntry(2, "Video file read?"),
    val step3StorageStart: UploadStepEntry = UploadStepEntry(3, "Storage upload started?"),
    val step4Progress: UploadStepEntry = UploadStepEntry(4, "Upload progress %"),
    val step5FirestoreDoc: UploadStepEntry = UploadStepEntry(5, "Firestore document created?"),
    val failedStep: Int? = null,
    val errorCode: String = "",
    val errorMessage: String = "",
) {
    val allEntries: List<UploadStepEntry>
        get() = listOf(step1Auth, step2FileRead, step3StorageStart, step4Progress, step5FirestoreDoc)

    val allPassed: Boolean
        get() = allEntries.all { it.status == UploadStepStatus.PASS }

    fun withStep(
        stepNumber: Int,
        status: UploadStepStatus,
        detail: String,
        errorCode: String = "",
        errorMessage: String = "",
    ): UploadStepLog {
        val updated = when (stepNumber) {
            1 -> copy(step1Auth = step1Auth.copy(status = status, detail = detail))
            2 -> copy(step2FileRead = step2FileRead.copy(status = status, detail = detail))
            3 -> copy(step3StorageStart = step3StorageStart.copy(status = status, detail = detail))
            4 -> copy(step4Progress = step4Progress.copy(status = status, detail = detail))
            5 -> copy(step5FirestoreDoc = step5FirestoreDoc.copy(status = status, detail = detail))
            else -> this
        }
        return if (status == UploadStepStatus.FAIL) {
            updated.copy(
                failedStep = stepNumber,
                errorCode = errorCode.ifBlank { "UNKNOWN_ERROR" },
                errorMessage = errorMessage.ifBlank { detail },
            )
        } else {
            updated
        }
    }

    companion object {
        fun initialForAuth(uid: String?): UploadStepLog {
            val cleanUid = uid?.trim().orEmpty()
            return if (cleanUid.isNotEmpty()) {
                UploadStepLog(
                    step1Auth = UploadStepEntry(
                        stepNumber = 1,
                        title = "User logged in?",
                        status = UploadStepStatus.PASS,
                        detail = "UID: $cleanUid",
                    ),
                )
            } else {
                UploadStepLog(
                    step1Auth = UploadStepEntry(
                        stepNumber = 1,
                        title = "User logged in?",
                        status = UploadStepStatus.FAIL,
                        detail = "NOT LOGGED IN",
                    ),
                    failedStep = 1,
                    errorCode = "ERROR_NOT_AUTHENTICATED",
                    errorMessage = "Login first",
                )
            }
        }
    }
}

/**
 * Extracts a structured machine-readable error code (Firebase Storage, Firestore, or exception
 * class name) so the Upload screen red error box always displays the real failure code.
 */
fun extractUploadErrorCode(error: Throwable?): String {
    if (error == null) return "UNKNOWN_ERROR"
    val chain = generateSequence(error) { it.cause }.toList()
    chain.filterIsInstance<VideoTooBigException>().firstOrNull()?.let {
        return com.example.ui.util.VideoCompressor.VIDEO_TOO_BIG_ERROR_CODE
    }
    chain.filterIsInstance<CloudinaryUploadHttpException>().firstOrNull()?.let { ex ->
        return "CLOUDINARY_HTTP_${ex.httpCode}"
    }
    chain.filterIsInstance<ChunkedUploadHttpException>().firstOrNull()?.let { ex ->
        return "STORAGE_HTTP_${ex.httpCode}"
    }
    chain.filterIsInstance<StorageException>().firstOrNull()?.let { ex ->
        val http = if (ex.httpResultCode > 0) "_HTTP_${ex.httpResultCode}" else ""
        return "STORAGE_${ex.errorCode}$http"
    }
    chain.filterIsInstance<FirebaseFirestoreException>().firstOrNull()?.let { ex ->
        return ex.code.name
    }
    val root = chain.lastOrNull() ?: error
    val msg = root.message.orEmpty()
    if (msg.contains("NOT LOGGED IN", ignoreCase = true) ||
        msg.contains("Login first", ignoreCase = true) ||
        msg.contains("signed in", ignoreCase = true)
    ) {
        return "ERROR_NOT_AUTHENTICATED"
    }
    return root::class.java.simpleName.ifBlank { "UNKNOWN_ERROR" }
}
