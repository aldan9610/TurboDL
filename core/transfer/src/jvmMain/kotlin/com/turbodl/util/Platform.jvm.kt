package com.turbodl.util

internal actual fun extMimeOf(ext: String): String? = DESKTOP_MIMES[ext]

internal actual fun logW(msg: String) {
    System.err.println("[TurboDL] $msg")
}

/** Mismos valores que MimeTypeMap de Android para lo que descarga la app. */
private val DESKTOP_MIMES = mapOf(
    "mp4" to "video/mp4", "m4v" to "video/mp4", "webm" to "video/webm",
    "mkv" to "video/x-matroska", "mov" to "video/quicktime", "avi" to "video/x-msvideo",
    "flv" to "video/x-flv", "ts" to "video/mp2t", "m4s" to "video/iso.segment",
    "m3u8" to "application/x-mpegURL", "mpd" to "application/dash+xml",
    "mp3" to "audio/mpeg", "m4a" to "audio/mp4", "aac" to "audio/aac",
    "ogg" to "audio/ogg", "opus" to "audio/opus", "flac" to "audio/flac",
    "wav" to "audio/x-wav", "jpg" to "image/jpeg", "jpeg" to "image/jpeg",
    "png" to "image/png", "gif" to "image/gif", "webp" to "image/webp",
    "pdf" to "application/pdf", "txt" to "text/plain", "zip" to "application/zip",
    "rar" to "application/vnd.rar", "7z" to "application/x-7z-compressed",
    "torrent" to "application/x-bittorrent"
)
