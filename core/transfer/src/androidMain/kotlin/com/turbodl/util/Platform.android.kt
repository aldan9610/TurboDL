package com.turbodl.util

import android.webkit.MimeTypeMap

internal actual fun extMimeOf(ext: String): String? =
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)

internal actual fun logW(msg: String) {
    android.util.Log.w("TurboDL", msg)
}
