import { CLOUDINARY, UPLOAD_LIMITS } from "./config.js";

const LAST_LOG_KEY = "kabrazo_last_upload_log_v18";

const IMAGE_EXT_RE = /\.(jpe?g|png|gif|webp|bmp|heic|heif|svg)$/i;
const VIDEO_EXT_RE = /\.(mp4|mov|webm|mkv|m4v|3gp|avi|ogg)$/i;

export function saveLastUploadLog(entry) {
  try {
    const payload = {
      stepNumber: entry.stepNumber ?? 0,
      stepTitle: entry.stepTitle || "",
      status: entry.status || "INFO",
      detail: entry.detail || "",
      errorCode: entry.errorCode || "",
      errorMessage: entry.errorMessage || "",
      timestamp: Date.now(),
    };
    localStorage.setItem(LAST_LOG_KEY, JSON.stringify(payload));
  } catch {
    // Ignore storage quota errors
  }
}

export function getLastUploadLog() {
  try {
    const raw = localStorage.getItem(LAST_LOG_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export function clearLastUploadLog() {
  try {
    localStorage.removeItem(LAST_LOG_KEY);
  } catch {
    // Ignore
  }
}

export function formatBytes(bytes) {
  const n = Math.max(0, Number(bytes) || 0);
  if (n >= 1024 * 1024 * 1024) return `${(n / (1024 * 1024 * 1024)).toFixed(2)} GB`;
  if (n >= 1024 * 1024) return `${(n / (1024 * 1024)).toFixed(2)} MB`;
  if (n >= 1024) return `${(n / 1024).toFixed(1)} KB`;
  return `${n} B`;
}

export function formatBytesProgress(sent, total) {
  return `${formatBytes(sent)} / ${formatBytes(total)}`;
}

export function isImageFile(file) {
  const type = (file?.type || "").toLowerCase();
  const name = file?.name || "";
  return type.startsWith("image/") || IMAGE_EXT_RE.test(name);
}

export function isVideoFile(file) {
  const type = (file?.type || "").toLowerCase();
  const name = file?.name || "";
  if (isImageFile(file)) return false;
  return type.startsWith("video/") || VIDEO_EXT_RE.test(name);
}

export function validateVideoFile(file) {
  if (!file) {
    return { ok: false, code: "NO_FILE_SELECTED", message: "Please select a video file first." };
  }
  if (isImageFile(file) || !isVideoFile(file)) {
    return { ok: false, code: "VIDEO_ONLY", message: UPLOAD_LIMITS.videoOnlyMessage };
  }
  if (file.size <= 0) {
    return { ok: false, code: "EMPTY_FILE", message: "Selected video file is empty (0 bytes)." };
  }
  if (file.size > 100 * 1024 * 1024) {
    return {
      ok: false,
      code: "VIDEO_TOO_BIG",
      message: "Video too big, please choose a video under 100 MB",
    };
  }
  return { ok: true };
}

export class CloudinaryHttpError extends Error {
  constructor(statusCode, message) {
    super(`Cloudinary HTTP ${statusCode}: ${message}`);
    this.name = "CloudinaryHttpError";
    this.statusCode = statusCode;
    this.code = `CLOUDINARY_HTTP_${statusCode}`;
  }
}

function extractCloudinaryError(body, fallback) {
  const text = (body || "").trim();
  if (!text) return fallback;
  try {
    const parsed = JSON.parse(text);
    const msg = parsed?.error?.message;
    if (msg && String(msg).trim()) return String(msg).trim();
  } catch {
    // Not JSON
  }
  return text.slice(0, 240);
}

function isRetryableStatus(status) {
  return status === 429 || (status >= 500 && status <= 599);
}

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

function makeUniqueUploadId() {
  const arr = new Uint8Array(12);
  crypto.getRandomValues(arr);
  return "kabrazo_web_" + Array.from(arr, (b) => b.toString(16).padStart(2, "0")).join("");
}

function uploadSingleChunkXhr({ chunkBlob, fileName, uniqueUploadId, rangeStart, rangeEnd, totalBytes, isChunked, onChunkProgress }) {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    xhr.open("POST", CLOUDINARY.uploadEndpoint, true);
    xhr.timeout = 180000;

    if (isChunked) {
      xhr.setRequestHeader("X-Unique-Upload-Id", uniqueUploadId);
      xhr.setRequestHeader("Content-Range", `bytes ${rangeStart}-${rangeEnd}/${totalBytes}`);
    }

    xhr.upload.onprogress = (ev) => {
      if (ev.lengthComputable && typeof onChunkProgress === "function") {
        onChunkProgress(ev.loaded);
      }
    };

    xhr.onload = () => {
      const status = xhr.status;
      const body = xhr.responseText || "";
      if (status >= 200 && status < 300) {
        resolve({ status, body });
      } else {
        const msg = extractCloudinaryError(body, `HTTP ${status}`);
        reject(new CloudinaryHttpError(status, msg));
      }
    };

    xhr.onerror = () => reject(new TypeError("Network error while uploading video chunk."));
    xhr.ontimeout = () => reject(new TypeError("Upload chunk timed out. Check your internet connection."));
    xhr.onabort = () => reject(new Error("Upload cancelled."));

    const formData = new FormData();
    formData.append("upload_preset", CLOUDINARY.uploadPreset);
    formData.append("file", chunkBlob, fileName);
    xhr.send(formData);
  });
}

/**
 * Streams a browser File (up to 500 MB) to Cloudinary in 6 MB File.slice() chunks.
 * Never loads the entire video into memory or converts to Base64.
 * Retries transient network / 429 / 5xx chunk failures automatically.
 */
export async function uploadVideoToCloudinary(file, { onBeforeStart, onProgress } = {}) {
  const totalBytes = file?.size || 0;
  if (totalBytes > 100 * 1024 * 1024) {
    const err = new Error("Video too big, please choose a video under 100 MB");
    err.code = "VIDEO_TOO_BIG";
    throw err;
  }
  const chunkSize = CLOUDINARY.chunkSizeBytes;
  const isChunked = totalBytes > chunkSize;
  const uniqueUploadId = makeUniqueUploadId();
  const safeName = (file.name || "kabrazo_video.mp4").replace(/[\r\n"\\/]/g, "_").slice(0, 120);

  if (typeof onBeforeStart === "function") {
    const mode = isChunked ? `chunked (${Math.round(chunkSize / (1024 * 1024))} MB chunks)` : "single multipart POST";
    onBeforeStart(`POST ${CLOUDINARY.uploadEndpoint} · preset=${CLOUDINARY.uploadPreset} · ${mode}`);
  }
  if (typeof onProgress === "function") {
    onProgress(0, 0, totalBytes);
  }

  let offset = 0;
  let finalBody = "";

  while (offset < totalBytes) {
    const endExclusive = Math.min(offset + chunkSize, totalBytes);
    const rangeEnd = endExclusive - 1;
    const chunkBlob = file.slice(offset, endExclusive, file.type || "video/mp4");
    const isLast = endExclusive >= totalBytes;

    let response = null;
    let lastError = null;
    const maxAttempts = CLOUDINARY.maxRetriesPerChunk + 1;

    for (let attempt = 0; attempt < maxAttempts; attempt++) {
      if (attempt > 0) {
        await sleep(750 * attempt);
      }
      try {
        response = await uploadSingleChunkXhr({
          chunkBlob,
          fileName: safeName,
          uniqueUploadId,
          rangeStart: offset,
          rangeEnd,
          totalBytes,
          isChunked,
          onChunkProgress: (loadedInChunk) => {
            const totalSent = Math.min(totalBytes, offset + loadedInChunk);
            const fraction = totalBytes > 0 ? totalSent / totalBytes : 0;
            if (typeof onProgress === "function") {
              onProgress(fraction, totalSent, totalBytes);
            }
          },
        });
        break;
      } catch (err) {
        lastError = err;
        const retryable = err instanceof CloudinaryHttpError
          ? isRetryableStatus(err.statusCode)
          : err?.name === "TypeError";
        if (!retryable || attempt >= maxAttempts - 1) {
          const lower = String(err?.message || "").toLowerCase();
          if (lower.includes("file size too large") || lower.includes("104857600")) {
            const friendly = new Error("Video too big, please choose a video under 100 MB");
            friendly.code = "VIDEO_TOO_BIG";
            throw friendly;
          }
          throw err;
        }
      }
    }

    if (!response) {
      throw lastError || new Error("Cloudinary chunk upload failed.");
    }

    offset = endExclusive;
    if (typeof onProgress === "function") {
      onProgress(offset / totalBytes, offset, totalBytes);
    }
    if (isLast) {
      finalBody = response.body;
    }
  }

  let json;
  try {
    json = JSON.parse(finalBody);
  } catch {
    throw new Error("Cloudinary returned an invalid JSON response.");
  }

  const secureUrl = String(json?.secure_url || "").trim();
  const publicId = String(json?.public_id || "").trim();
  if (!secureUrl || !publicId) {
    throw new Error("Cloudinary response is missing secure_url or public_id.");
  }

  return {
    secure_url: secureUrl,
    public_id: publicId,
    bytes: Number(json?.bytes) > 0 ? Number(json.bytes) : totalBytes,
    durationSec: Number(json?.duration) > 0 ? Number(json.duration) : 0,
  };
}
