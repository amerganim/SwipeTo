package dev.swipeto.sender

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import dev.swipeto.sender.handoff.LinkState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * The SwipeTo tile in Quick Settings: pull down while watching anything and tap it to send what plays
 * to the screen used last; while a screen plays, tap it to bring it back. A way to send without the
 * lift gesture (in bed, on a desk, with one hand).
 */
class SendTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val engine get() = (application as SwipeToApp).engine

    override fun onStartListening() {
        engine.startInBackground()
        refresh()
    }

    override fun onClick() {
        scope.launch {
            val message = if (engine.link.value is LinkState.Remote) {
                engine.bringBack().join()
                "Back on your phone"
            } else {
                engine.sendNow()
            }
            Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
            refresh()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val link = engine.link.value
        val screen = engine.lastScreenName()
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_swipeto)
        tile.label = "SwipeTo"
        when {
            link is LinkState.Remote -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= 29) tile.subtitle = "On ${link.receiverName} · bring back"
            }
            engine.sendable() != null && screen != null -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= 29) tile.subtitle = "Send to $screen"
            }
            else -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= 29) tile.subtitle = if (screen == null) "No screen yet" else "Nothing playing"
            }
        }
        tile.updateTile()
    }
}
