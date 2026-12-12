package dev.swipeto.sender.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.swipeto.sender.MainViewModel
import dev.swipeto.sender.apps.MediaNotificationListener

/** Which of the grants for sending from other apps are in place. */
data class SetupStatus(val access: Boolean, val media: Boolean, val overlay: Boolean, val notify: Boolean, val usage: Boolean) {
    /** The ones that matter for sending from other apps (usage access is a nice-to-have). */
    val essentials: List<Boolean> get() = listOf(access, media, overlay, notify)
    val done: Int get() = essentials.count { it }
    val complete: Boolean get() = essentials.all { it }
}

/** The current [SetupStatus], looked at again each time the user comes back from Android's settings. */
@Composable
fun rememberSetupStatus(engine: MainViewModel): Pair<SetupStatus, () -> Unit> {
    val context = LocalContext.current
    val access by engine.mediaAccess.collectAsStateWithLifecycle()
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumed++ }
    val status = remember(resumed, access) {
        SetupStatus(
            access = engine.mediaWatcher.hasAccess,
            media = engine.mediaResolver.hasPermission && engine.recentMedia.hasPermission,
            overlay = Settings.canDrawOverlays(context),
            notify = Build.VERSION.SDK_INT < 33 || granted(context, Manifest.permission.POST_NOTIFICATIONS),
            usage = engine.foregroundApp.hasAccess,
        )
    }
    return status to { resumed++ }
}

/**
 * Each permission for sending from other apps, in plain words, with its own button. Grants happen on
 * Android's own screens or dialogs; this only explains and opens them.
 */
@Composable
fun PermissionChecklist(engine: MainViewModel, status: SetupStatus, refresh: () -> Unit) {
    val context = LocalContext.current
    val askMedia = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    fun open(intent: Intent) = context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Requirement(
            done = status.access,
            icon = Icons.Filled.PlayCircle,
            title = "See what's playing",
            why = "Notification access shows SwipeTo which app plays what, and where. Your notifications are never read.",
            button = "Allow",
            tag = "grant-media-access",
        ) {
            val component = ComponentName(context, MediaNotificationListener::class.java)
            open(
                if (Build.VERSION.SDK_INT >= 30) {
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
                } else {
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                },
            )
        }
        Requirement(
            done = status.media,
            icon = Icons.Filled.PhotoLibrary,
            title = "Photos and videos",
            why = "To find the video another app plays, and send the photos you share.",
            button = "Allow",
            tag = "grant-videos",
        ) { askMedia.launch((engine.recentMedia.permissions + engine.mediaResolver.permission).distinct().toTypedArray()) }
        Requirement(
            done = status.overlay,
            icon = Icons.Filled.Layers,
            title = "Swipe bubble",
            why = "Shows the small bubble you swipe on over Gallery, YouTube and other apps.",
            button = "Allow",
            tag = "grant-overlay",
        ) { open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))) }
        Requirement(
            done = status.notify,
            icon = Icons.Filled.Notifications,
            title = "Remote control",
            why = "Play, pause, seek and bring back from your notifications and lock screen.",
            button = "Allow",
            tag = "grant-notifications",
        ) { if (Build.VERSION.SDK_INT >= 33) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }
        Requirement(
            done = status.usage,
            icon = Icons.Filled.Apps,
            title = "Know which app is open (optional)",
            why = "Lets a lift in Gallery or a browser offer photos or show how to share. Only the app's name is read.",
            button = "Allow",
            tag = "grant-usage",
        ) { open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}"))) }
    }
}

@Composable
private fun Requirement(done: Boolean, icon: ImageVector, title: String, why: String, button: String, tag: String, grant: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).background(
                    if (done) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primaryContainer,
                    CircleShape,
                ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (done) Icons.Filled.Check else icon,
                    null,
                    Modifier.size(22.dp),
                    tint = if (done) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(why, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.width(10.dp))
            if (done) {
                Text("On", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.labelLarge)
            } else {
                FilledTonalButton(onClick = grant, modifier = Modifier.testTag(tag)) { Text(button) }
            }
        }
    }
}

/** Debug: every field each playing app shares through its media session. */
@Composable
fun MediaSessionsDebug(engine: MainViewModel) {
    val list by engine.mediaWatcher.sessions.collectAsStateWithLifecycle()
    if (list.isEmpty()) Text("No app is playing anything right now.", style = MaterialTheme.typography.bodySmall)
    list.forEach { s ->
        Surface(Modifier.fillMaxWidth().padding(top = 6.dp), shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(10.dp)) {
                val mono = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                Text("${s.appLabel} (${s.packageName})", style = MaterialTheme.typography.labelLarge)
                Text("state     ${s.state} at ${s.positionNow()?.let(::clock) ?: "?"} of ${s.durationMs?.let(::clock) ?: "?"}", style = mono)
                Text("title     ${s.title ?: "—"}", style = mono)
                (s.metadata + s.details).forEach { (k, v) -> Text("$k = $v", style = mono) }
            }
        }
    }
}

private fun granted(context: Context, permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

private fun clock(ms: Long): String = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)
