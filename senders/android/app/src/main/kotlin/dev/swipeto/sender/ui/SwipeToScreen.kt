package dev.swipeto.sender.ui

import android.Manifest
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.PlayerView
import dev.swipeto.protocol.MediaKind
import dev.swipeto.sender.Album
import dev.swipeto.sender.MainViewModel
import dev.swipeto.sender.PairingRequest
import dev.swipeto.sender.R
import dev.swipeto.sender.ReceiverItem
import dev.swipeto.sender.Source
import dev.swipeto.sender.aim.AimState
import dev.swipeto.sender.aim.Swipe
import dev.swipeto.sender.handoff.LinkState
import kotlinx.coroutines.launch

private enum class Destination { HOME, SETTINGS, SETUP }

/** The app: first-run walkthrough and setup, then home (or the remote while a screen plays), settings. */
@Composable
fun SwipeToScreen(viewModel: MainViewModel) {
    val onboarded by viewModel.settings.onboarded.collectAsStateWithLifecycle()
    val setupSeen by viewModel.settings.setupSeen.collectAsStateWithLifecycle()
    val pairing by viewModel.pairing.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf(Destination.HOME) }
    val view = LocalView.current
    LaunchedEffect(Unit) { viewModel.haptics.collect { view.play(it) } }

    when {
        !onboarded -> OnboardingScreen(onDone = viewModel::finishOnboarding)
        !setupSeen -> SetupScreen(viewModel, onDone = { viewModel.settings.setSetupSeen(true) })
        page == Destination.SETTINGS -> {
            BackHandler { page = Destination.HOME }
            SettingsScreen(viewModel, onBack = { page = Destination.HOME }, onOpenSetup = { page = Destination.SETUP })
        }
        page == Destination.SETUP -> {
            BackHandler { page = Destination.SETTINGS }
            SetupScreen(viewModel, onDone = { page = Destination.SETTINGS })
        }
        else -> Home(viewModel, onSettings = { page = Destination.SETTINGS }, onSetup = { page = Destination.SETUP })
    }
    pairing?.let { PairDialog(it, onSubmit = viewModel::submitCode, onCancel = viewModel::cancelPairing) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Home(viewModel: MainViewModel, onSettings: () -> Unit, onSetup: () -> Unit) {
    val video by viewModel.media.collectAsStateWithLifecycle()
    val album by viewModel.album.collectAsStateWithLifecycle()
    val external by viewModel.external.collectAsStateWithLifecycle()
    val link by viewModel.link.collectAsStateWithLifecycle()
    val receivers by viewModel.receivers.collectAsStateWithLifecycle()
    val aim by viewModel.aimState.collectAsStateWithLifecycle()
    val debugOn by viewModel.settings.debugOverlay.collectAsStateWithLifecycle()
    val otherApps by viewModel.settings.otherApps.collectAsStateWithLifecycle()
    val aimDebug by viewModel.aimDebug.collectAsStateWithLifecycle()
    val needsCamera by viewModel.needsCameraPermission.collectAsStateWithLifecycle()
    val (setup, _) = rememberSetupStatus(viewModel)
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { viewModel.notices.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(Unit) { viewModel.hints.collect { snackbar.showSnackbar(it) } }

    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), viewModel::onCameraPermissionResult)
    LaunchedEffect(needsCamera, video != null) {
        // Ask once there is something to send; until then the camera would have nothing to do.
        if (needsCamera && video != null) cameraPermission.launch(Manifest.permission.CAMERA)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK)) { uris ->
        if (uris.isNotEmpty()) viewModel.onMediaPicked(uris)
    }
    val pick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(32.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.ic_stat_swipeto), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text("SwipeTo", fontWeight = FontWeight.SemiBold)
                    }
                },
                actions = { IconButton(onClick = onSettings, modifier = Modifier.testTag("settings")) { Icon(Icons.Filled.Settings, "Settings") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val state = link
        if (state is LinkState.Remote) {
            RemoteControl(
                state = state,
                album = album,
                onTogglePlay = viewModel::togglePlay,
                onSeek = viewModel::seekTo,
                onVolume = viewModel::setVolume,
                onPage = viewModel::pageRemote,
                onBringBack = { viewModel.bringBack() },
                onStop = viewModel::stopOnScreen,
                modifier = Modifier.padding(padding).swipes(viewModel.swipes, horizontal = album?.isAlbum == true) { swipe ->
                    if (swipe != Swipe.UP) scope.launch { viewModel.onSwipe(swipe) }
                },
            )
            return@Scaffold
        }
        val canSend = (video != null || external != null) && state is LinkState.Idle
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                when {
                    video != null -> PlayerCard(viewModel, album, aim, title = video!!.title, onChange = pick)
                    external != null -> PlayingElsewhereCard(external!!, onPick = pick)
                    else -> EmptyCard(onPick = pick)
                }
            }
            if (otherApps && !setup.complete) item { SetupCard(setup.done, setup.essentials.size, onSetup) }
            if (debugOn) item { DebugPanel(aimDebug, aim, viewModel::simulateAim, viewModel::forgetDirections) }
            item {
                Row(Modifier.padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Your screens", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    if (receivers.isNotEmpty()) Text("${receivers.size} nearby", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (receivers.isEmpty()) {
                item { SearchingCard() }
            } else {
                items(receivers, key = { it.receiver.id }) { item ->
                    ScreenCard(
                        item = item,
                        busy = (state as? LinkState.Connecting)?.receiverName == item.receiver.name || (state as? LinkState.Pairing)?.receiverName == item.receiver.name,
                        canSend = canSend,
                        onSend = { viewModel.sendTo(item.receiver) },
                        onPair = { viewModel.pair(item.receiver) },
                        onIdentify = { viewModel.identify(item.receiver) },
                    )
                }
            }
        }
    }
}

/** SwipeTo's own player: swipe up on it while aimed to send. */
@Composable
private fun PlayerCard(viewModel: MainViewModel, album: Album?, aim: AimState, title: String, onChange: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column {
            VideoArea(viewModel, hasVideo = true, album = album, aim = aim, onPick = onChange)
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onChange) { Text("Change") }
            }
            val what = if (album?.current?.kind == MediaKind.IMAGE) "photo" else "video"
            Text(
                if (aim is AimState.Targeted) "Swipe up on the $what to send it to ${aim.target.name}" else "Lift the phone toward a screen, then swipe up on the $what",
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Another app plays something SwipeTo can send (Gallery's player, YouTube...). */
@Composable
private fun PlayingElsewhereCard(source: Source, onPick: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.PlayCircle, null, tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Playing on this phone", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(source.item.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "Tap Send next to a screen below, or lift the phone toward it and swipe up on the bubble.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton(onClick = onPick, contentPadding = PaddingValues(0.dp)) { Text("Pick something else") }
        }
    }
}

/** Nothing to send yet. */
@Composable
private fun EmptyCard(onPick: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = Color.Transparent) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f), MaterialTheme.colorScheme.surfaceContainerLow)))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(64.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.VideoLibrary, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(14.dp))
            Text("Watch something, then send it", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(
                "Play a video in Gallery or YouTube, or pick videos and photos here. Then lift the phone toward a screen and swipe up.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onPick, modifier = Modifier.testTag("pick")) {
                Icon(Icons.Filled.VideoLibrary, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Pick videos or photos")
            }
            Spacer(Modifier.height(8.dp))
            Text("Tip: in any app, Share → your screen sends exactly what you see.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun SetupCard(done: Int, total: Int, onSetup: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Send from any app", style = MaterialTheme.typography.titleSmall)
                Text("$done of $total permissions on. Finish setup to swipe from Gallery, YouTube and more.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(onClick = onSetup) { Text("Set up") }
        }
    }
}

/** A screen on this Wi-Fi: ready (paired) or to pair, with Identify and Send. */
@Composable
private fun ScreenCard(item: ReceiverItem, busy: Boolean, canSend: Boolean, onSend: () -> Unit, onPair: () -> Unit, onIdentify: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).background(
                    if (item.paired) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                    RoundedCornerShape(14.dp),
                ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Tv, null, tint = if (item.paired) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(item.receiver.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(if (item.paired) ReadyGreen else MaterialTheme.colorScheme.outline, CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (item.paired) "Ready" + (item.lastUsed?.let { " · used " + DateUtils.getRelativeTimeSpanString(it, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS) } ?: "")
                        else "Not paired yet",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            when {
                busy -> CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp)
                !item.paired -> OutlinedButton(onClick = onPair, modifier = Modifier.testTag("pair-${item.receiver.id}")) { Text("Pair") }
                else -> {
                    IconButton(onClick = onIdentify) { Icon(Icons.Outlined.Lightbulb, "Make ${item.receiver.name} glow") }
                    Button(onClick = onSend, enabled = canSend, modifier = Modifier.testTag("send-${item.receiver.id}")) {
                        Icon(Icons.Filled.CastConnected, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Send")
                    }
                }
            }
        }
    }
}

/** No screen found yet: what to check, in plain words. */
@Composable
private fun SearchingCard() {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text("Looking for screens on this Wi-Fi…", style = MaterialTheme.typography.titleSmall)
            }
            listOf(
                "Is SwipeTo running on the PC? Look for the S icon next to its clock.",
                "Are the phone and the PC on the same Wi-Fi? Guest networks keep devices apart.",
                "On the PC, allow SwipeTo on private networks in its Settings.",
            ).forEach { Text("•  $it", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun VideoArea(viewModel: MainViewModel, hasVideo: Boolean, album: Album?, aim: AimState, onPick: () -> Unit) {
    val scope = rememberCoroutineScope()
    val photo by viewModel.photo.collectAsStateWithLifecycle()
    val isPhoto = album?.current?.kind == MediaKind.IMAGE
    val fly = remember { Animatable(0f) } // 0 = in place, 1 = flown off the top
    var heightPx by remember { mutableFloatStateOf(0f) }
    val targeted = aim is AimState.Targeted
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .onSizeChanged { heightPx = it.height.toFloat() }
            .then(if (targeted) Modifier.border(3.dp, Accent, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)) else Modifier)
            .background(Color.Black, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .swipes(viewModel.swipes, horizontal = album?.isAlbum == true) { swipe ->
                if (!hasVideo) return@swipes
                if (swipe == Swipe.LEFT || swipe == Swipe.RIGHT) {
                    scope.launch { viewModel.onSwipe(swipe) }
                    return@swipes
                }
                if (swipe != Swipe.UP) return@swipes
                scope.launch {
                    if (viewModel.aimState.value !is AimState.Targeted) {
                        viewModel.onSwipe(swipe) // explains what to do instead
                        return@launch
                    }
                    // The video flies up towards the screen while the handoff runs; it drops back if it fails.
                    val flight = launch { fly.animateTo(1f, tween(280)) }
                    val sent = viewModel.onSwipe(swipe)
                    flight.join()
                    if (!sent) fly.animateTo(0f, tween(220))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (hasVideo) {
            val flying = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = -fly.value * heightPx * 1.2f
                    scaleX = 1f - 0.3f * fly.value
                    scaleY = 1f - 0.3f * fly.value
                }
                .alpha(1f - fly.value)
            if (isPhoto) {
                photo?.let { Image(it.asImageBitmap(), album?.current?.title, flying, contentScale = ContentScale.Fit) }
                    ?: CircularProgressIndicator()
            } else {
                AndroidView(factory = { context -> PlayerView(context).apply { player = viewModel.player } }, modifier = flying)
            }
            AimBanner(aim, Modifier.align(Alignment.TopCenter).padding(top = 10.dp))
            if (album?.isAlbum == true) AlbumCounter(album, Modifier.align(Alignment.BottomEnd).padding(10.dp))
        } else {
            Button(onClick = onPick, modifier = Modifier.testTag("pick")) { Text("Pick videos or photos") }
        }
    }
}

@Composable
private fun AlbumCounter(album: Album, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(50), color = Color.Black.copy(alpha = 0.6f)) {
        Text("${album.index + 1} / ${album.items.size}", Modifier.padding(horizontal = 10.dp, vertical = 4.dp), color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}

/** The phone as the screen's remote: what plays where, seek, play/pause, volume, bring back. */
@Composable
private fun RemoteControl(
    state: LinkState.Remote,
    album: Album?,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onVolume: (Int) -> Unit,
    onPage: (Int) -> Unit,
    onBringBack: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    var volumeDrag by remember { mutableStateOf<Float?>(null) }
    val duration = state.durationMs?.takeIf { it > 0 }
    val isPhoto = state.kind == MediaKind.IMAGE

    Column(modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(shape = MaterialTheme.shapes.large, color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
            Column(
                Modifier
                    .background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.surfaceContainerLow)))
                    .padding(24.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (state.reconnecting) {
                    Icon(Icons.Filled.SyncProblem, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(12.dp))
                    Text("Reconnecting to ${state.receiverName}…", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    Text("It keeps playing there meanwhile.", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                } else {
                    Icon(Icons.Filled.Tv, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(10.dp))
                    val verb = when {
                        state.starting -> "Starting on"
                        isPhoto -> "Showing on"
                        else -> "Playing on"
                    }
                    Text("$verb ${state.receiverName}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(4.dp))
                    Text(state.title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (album?.isAlbum == true && isPhoto) Text("${album.index + 1} of ${album.items.size}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        if (isPhoto) {
            if (album?.isAlbum == true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledIconButton(onClick = { onPage(-1) }, modifier = Modifier.size(64.dp)) { Icon(Icons.Filled.SkipPrevious, "Previous", Modifier.size(32.dp)) }
                    Spacer(Modifier.width(32.dp))
                    FilledIconButton(onClick = { onPage(+1) }, modifier = Modifier.size(64.dp)) { Icon(Icons.Filled.SkipNext, "Next", Modifier.size(32.dp)) }
                }
                Spacer(Modifier.height(8.dp))
                Text("or swipe left and right here", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        } else {
            if (duration != null) {
                Slider(
                    value = if (dragging) dragValue else (state.positionMs.toFloat() / duration).coerceIn(0f, 1f),
                    onValueChange = {
                        dragging = true
                        dragValue = it
                    },
                    onValueChangeFinished = {
                        onSeek((dragValue * duration).toLong())
                        dragging = false
                    },
                    modifier = Modifier.testTag("seek"),
                )
                Row(Modifier.fillMaxWidth()) {
                    Text(formatTime(if (dragging) (dragValue * duration).toLong() else state.positionMs), style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.weight(1f))
                    Text(formatTime(duration), style = MaterialTheme.typography.labelMedium)
                }
            } else {
                Text(formatTime(state.positionMs), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onSeek(state.positionMs - 10_000) }, modifier = Modifier.size(56.dp)) { Icon(Icons.Filled.Replay10, "Back 10 seconds", Modifier.size(32.dp)) }
                Spacer(Modifier.width(20.dp))
                FilledIconButton(onClick = onTogglePlay, modifier = Modifier.size(76.dp).testTag("play-pause")) {
                    Icon(if (state.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (state.playing) "Pause" else "Play", Modifier.size(40.dp))
                }
                Spacer(Modifier.width(20.dp))
                IconButton(onClick = { onSeek(state.positionMs + 10_000) }, modifier = Modifier.size(56.dp)) { Icon(Icons.Filled.Forward10, "Forward 10 seconds", Modifier.size(32.dp)) }
            }
            state.volume?.let { level ->
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Filled.VolumeDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Slider(
                        value = volumeDrag ?: (level / 100f),
                        onValueChange = { volumeDrag = it },
                        onValueChangeFinished = {
                            volumeDrag?.let { onVolume((it * 100).toInt()) }
                            volumeDrag = null
                        },
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp).testTag("volume"),
                    )
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("Your phone's volume buttons work too", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            }
        }
        Spacer(Modifier.weight(1f))
        FilledTonalButton(onClick = onBringBack, modifier = Modifier.fillMaxWidth().height(52.dp).testTag("bring-back")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Bring back to phone")
        }
        TextButton(onClick = onStop) {
            Icon(Icons.Filled.Stop, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Stop on ${state.receiverName}")
        }
        SwipeDownHint()
    }
}

@Composable
private fun PairDialog(request: PairingRequest, onSubmit: (String) -> Unit, onCancel: () -> Unit) {
    var code by rememberSaveable(request.attempt) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        icon = { Icon(Icons.Filled.Tv, null) },
        title = { Text("Pair with ${request.receiverName}") },
        text = {
            Column {
                Text(
                    if (request.attempt == 1) "Type the 6-digit code shown on ${request.receiverName}. You only do this once." else "That code didn't match. Try again.",
                    color = if (request.attempt == 1) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { value ->
                        code = value.filter(Char::isDigit).take(6)
                        if (code.length == 6) onSubmit(code)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    textStyle = MaterialTheme.typography.headlineMedium.copy(letterSpacing = 8.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth().testTag("pair-code"),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSubmit(code) }, enabled = code.length == 6, modifier = Modifier.testTag("pair-confirm")) { Text("Pair") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}

/** At most this many items in one pick (an album). */
private const val MAX_PICK = 50

private fun formatTime(ms: Long): String {
    val total = (ms.coerceAtLeast(0) / 1000)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
