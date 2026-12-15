package com.slopnotes.app.system

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.slopnotes.app.R
import com.slopnotes.app.SlopNotesApp
import com.slopnotes.app.domain.export.MarkdownExportGenerator
import com.slopnotes.app.ui.quicknote.QuickNoteActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Quick Settings Tile that opens [QuickNoteActivity] on top of any app.
 * Uses [PendingIntent] on Android 14+ (API 34) and falls back cleanly on API 26–33.
 */
class QuickNoteTileService : TileService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onTileAdded() {
        super.onTileAdded()
        applyTileState(subtitleText = null)
    }

    override fun onStartListening() {
        super.onStartListening()
        applyTileState(subtitleText = null)

        serviceScope.launch {
            val subtitle = try {
                val container = (application as SlopNotesApp).container
                val prefs = container.preferences.readState()
                if (prefs.appLockEnabled) {
                    null
                } else {
                    val count = MarkdownExportGenerator.selectNotes(
                        container.database.noteDao().getActive(),
                    ).size
                    getString(R.string.feed_new_count, count)
                }
            } catch (_: Throwable) {
                null
            }
            withContext(Dispatchers.Main) {
                applyTileState(subtitleText = subtitle)
            }
        }
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, QuickNoteActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pendingIntent = PendingIntent.getActivity(
                    this,
                    0,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                startActivityAndCollapse(pendingIntent)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        } catch (_: Throwable) {
            runCatching { startActivity(intent) }
        }
    }

    private fun applyTileState(subtitleText: String?) {
        runCatching {
            val tile = qsTile ?: return
            tile.state = Tile.STATE_INACTIVE
            tile.label = getString(R.string.qs_tile_label)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = subtitleText
            }
            tile.updateTile()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
