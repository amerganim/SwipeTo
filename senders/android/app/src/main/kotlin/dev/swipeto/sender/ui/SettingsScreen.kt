package dev.swipeto.sender.ui

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.swipeto.sender.MainViewModel
import dev.swipeto.sender.R
import dev.swipeto.sender.SendTileService
import dev.swipeto.sender.aim.Sensitivity

/** Settings, in sections: sending, other apps, screens, about, advanced. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(engine: MainViewModel, onBack: () -> Unit, onOpenSetup: () -> Unit) {
    val settings = engine.settings
    val sensitivity by settings.sensitivity.collectAsStateWithLifecycle()
    val raise by settings.raiseToAim.collectAsStateWithLifecycle()
    val camera by settings.cameraTargeting.collectAsStateWithLifecycle()
    val debug by settings.debugOverlay.collectAsStateWithLifecycle()
    val prepare by settings.prepareScreen.collectAsStateWithLifecycle()
    val otherApps by settings.otherApps.collectAsStateWithLifecycle()
    val (status, refresh) = rememberSetupStatus(engine)
    val context = LocalContext.current
    var screensVersion by remember { mutableIntStateOf(0) }
    val screens = remember(screensVersion) { engine.pairedScreens() }
    var forgetting by remember { mutableStateOf<Pair<String, String>?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SectionTitle("Sending") }
            item {
                Group {
                    SettingSwitch("Lift to send", "Lift the phone toward a screen, then swipe up.", raise, settings::setRaiseToAim)
                    SettingSwitch(
                        "Instant start",
                        "The screen you used last quietly loads what you watch, so a swipe starts it at once. Uses that screen's Wi-Fi.",
                        prepare,
                        settings::setPrepareScreen,
                    )
                    SettingSwitch(
                        "Find the screen with the camera",
                        "With several screens nearby, the camera reads the code on the one you point at, while SwipeTo is open. Nothing is recorded.",
                        camera,
                        settings::setCameraTargeting,
                    )
                    Column {
                        Text("Sensitivity", style = MaterialTheme.typography.titleSmall)
                        Text("How easily lifting and swiping trigger.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(8.dp))
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            Sensitivity.entries.forEachIndexed { i, value ->
                                SegmentedButton(
                                    selected = sensitivity == value,
                                    onClick = { settings.setSensitivity(value) },
                                    shape = SegmentedButtonDefaults.itemShape(i, Sensitivity.entries.size),
                                ) { Text(value.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            }
                        }
                    }
                }
            }

            item { SectionTitle("From other apps") }
            item {
                Group {
                    SettingSwitch(
                        "Send from any app",
                        "Gallery, YouTube, browsers: lift toward a screen and swipe up on the SwipeTo bubble, or use Share → your screen.",
                        otherApps,
                        settings::setOtherApps,
                    )
                    if (otherApps) {
                        PermissionChecklist(engine, status, refresh)
                        if (Build.VERSION.SDK_INT >= 33) {
                            OutlinedButton(
                                onClick = {
                                    val bar = context.getSystemService(StatusBarManager::class.java)
                                    bar.requestAddTileService(
                                        ComponentName(context, SendTileService::class.java),
                                        "SwipeTo",
                                        Icon.createWithResource(context, R.drawable.ic_stat_swipeto),
                                        context.mainExecutor,
                                    ) { result ->
                                        if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
                                            Toast.makeText(context, "The SwipeTo tile is already in Quick Settings.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Add the SwipeTo tile to Quick Settings") }
                        }
                    }
                }
            }

            item { SectionTitle("Your screens") }
            item {
                Group {
                    if (screens.isEmpty()) {
                        Text("No screen paired yet. On the home screen, tap Pair next to a screen.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                    screens.forEach { (id, name) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Tv, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            TextButton(onClick = { forgetting = id to name }) { Text("Forget") }
                        }
                    }
                }
            }

            item { SectionTitle("About") }
            item {
                Group {
                    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "" }
                    Text("SwipeTo $version", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Lift your phone toward a screen and swipe up: what you watch continues there. Everything stays on your Wi-Fi: " +
                            "videos and photos go straight from this phone to your screen, never to a server.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenSetup) { Text("Setup guide") }
                        OutlinedButton(onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }) { Text("Source code") }
                    }
                }
            }

            item { SectionTitle("Advanced") }
            item {
                Group {
                    SettingSwitch("Sensor debug", "Live sensor values, an Aim button, and what each playing app shares.", debug, settings::setDebugOverlay)
                    OutlinedButton(onClick = engine::forgetDirections) { Text("Forget learned screen directions") }
                    if (debug) MediaSessionsDebug(engine)
                }
            }
        }
    }

    forgetting?.let { (id, name) ->
        AlertDialog(
            onDismissRequest = { forgetting = null },
            title = { Text("Forget $name?") },
            text = { Text("This phone will need $name's 6-digit code again before it can send there.") },
            confirmButton = {
                TextButton(onClick = {
                    engine.forget(id)
                    forgetting = null
                    screensVersion++
                }) { Text("Forget") }
            },
            dismissButton = { TextButton(onClick = { forgetting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, Modifier.padding(start = 4.dp, top = 8.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { content() }
    }
}

@Composable
fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private const val SOURCE_URL = "https://github.com/amerganim/SwipeTo"
