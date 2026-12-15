package com.slopnotes.app.domain.share

import android.net.Uri

/** Content received from another app via `ACTION_SEND` or `ACTION_SEND_MULTIPLE`. */
data class SharedPayload(
    val text: String? = null,
    val imageUris: List<Uri> = emptyList(),
)
