package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LastUploadLogRecord(
    val stepNumber: Int = 0,
    val stepTitle: String = "",
    val status: String = "",
    val detail: String = "",
    val errorCode: String = "",
    val errorMessage: String = "",
    val timestampMs: Long = 0L,
) {
    val hasEntry: Boolean
        get() = stepNumber > 0 || stepTitle.isNotBlank() || errorMessage.isNotBlank() || status.isNotBlank()
}

/**
 * Synchronous crash-safe localStorage equivalent backed by SharedPreferences `.commit()`.
 * Writes directly to disk BEFORE every upload step so that even if a native SIGSEGV/SIGABRT
 * or uncaught exception kills the Android process, reopening the app shows the exact last
 * step reached and error right on the Profile screen.
 */
object UploadCrashLogStore {
    const val PREFS_NAME = "kabrazo_upload_crash_log"
    private const val KEY_STEP_NUMBER = "last_upload_step_number"
    private const val KEY_STEP_TITLE = "last_upload_step_title"
    private const val KEY_STATUS = "last_upload_status"
    private const val KEY_DETAIL = "last_upload_detail"
    private const val KEY_ERROR_CODE = "last_upload_error_code"
    private const val KEY_ERROR_MESSAGE = "last_upload_error_message"
    private const val KEY_TIMESTAMP = "last_upload_timestamp_ms"

    @Volatile
    private var appPrefs: SharedPreferences? = null

    @Volatile
    private var handlerInstalled = false

    private val _lastRecord = MutableStateFlow(LastUploadLogRecord())
    val lastRecord: StateFlow<LastUploadLogRecord> = _lastRecord.asStateFlow()

    fun init(context: Context) {
        val prefs = appPrefs ?: context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .also { appPrefs = it }
        _lastRecord.value = readFromPrefs(prefs)
    }

    private fun readFromPrefs(prefs: SharedPreferences): LastUploadLogRecord = LastUploadLogRecord(
        stepNumber = prefs.getInt(KEY_STEP_NUMBER, 0),
        stepTitle = prefs.getString(KEY_STEP_TITLE, "").orEmpty(),
        status = prefs.getString(KEY_STATUS, "").orEmpty(),
        detail = prefs.getString(KEY_DETAIL, "").orEmpty(),
        errorCode = prefs.getString(KEY_ERROR_CODE, "").orEmpty(),
        errorMessage = prefs.getString(KEY_ERROR_MESSAGE, "").orEmpty(),
        timestampMs = prefs.getLong(KEY_TIMESTAMP, 0L),
    )

    fun saveStepSync(
        context: Context? = null,
        stepNumber: Int,
        stepTitle: String,
        status: String,
        detail: String = "",
        errorCode: String = "",
        errorMessage: String = "",
    ) {
        val prefs = appPrefs ?: context?.applicationContext
            ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.also { appPrefs = it }
        val now = System.currentTimeMillis()
        val record = LastUploadLogRecord(
            stepNumber = stepNumber,
            stepTitle = stepTitle.take(200),
            status = status.take(32),
            detail = detail.take(500),
            errorCode = errorCode.take(120),
            errorMessage = errorMessage.take(800),
            timestampMs = now,
        )
        runCatching {
            prefs?.edit()
                ?.putInt(KEY_STEP_NUMBER, record.stepNumber)
                ?.putString(KEY_STEP_TITLE, record.stepTitle)
                ?.putString(KEY_STATUS, record.status)
                ?.putString(KEY_DETAIL, record.detail)
                ?.putString(KEY_ERROR_CODE, record.errorCode)
                ?.putString(KEY_ERROR_MESSAGE, record.errorMessage)
                ?.putLong(KEY_TIMESTAMP, record.timestampMs)
                ?.commit() // Synchronous disk flush to survive immediate native/process crash
        }
        _lastRecord.value = record
    }

    fun getLastRecord(context: Context? = null): LastUploadLogRecord {
        val prefs = appPrefs ?: context?.applicationContext
            ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.also { appPrefs = it }
        return if (prefs != null) {
            readFromPrefs(prefs).also { _lastRecord.value = it }
        } else {
            _lastRecord.value
        }
    }

    fun clear(context: Context? = null) {
        val prefs = appPrefs ?: context?.applicationContext
            ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.also { appPrefs = it }
        runCatching { prefs?.edit()?.clear()?.commit() }
        _lastRecord.value = LastUploadLogRecord()
    }

    fun installUncaughtExceptionLogger(context: Context) {
        init(context)
        if (handlerInstalled) return
        handlerInstalled = true
        val appCtx = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val current = getLastRecord(appCtx)
                val code = extractUploadErrorCode(throwable)
                val msg = "${throwable::class.java.simpleName}: ${throwable.message ?: "Process crash"} [thread=${thread.name}]"
                saveStepSync(
                    context = appCtx,
                    stepNumber = current.stepNumber.coerceAtLeast(0),
                    stepTitle = current.stepTitle.ifBlank { "App crash" },
                    status = "CRASH",
                    detail = current.detail,
                    errorCode = code,
                    errorMessage = msg,
                )
            } catch (_: Throwable) {
                // Never mask original exception
            } finally {
                previous?.uncaughtException(thread, throwable)
            }
        }
    }
}
