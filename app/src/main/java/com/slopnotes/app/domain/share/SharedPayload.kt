package com.slopnotes.app.domain.share

import android.net.Uri

/** Content received from another app via `ACTION_SEND` or `ACTION_SEND_MULTIPLE`. */
data class SharedPayload(
    val text: String? = null,
    val mediaUris: List<Uri> = emptyList(),
    val mimeType: String? = null,
)
