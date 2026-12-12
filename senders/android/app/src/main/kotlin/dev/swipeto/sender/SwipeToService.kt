package dev.swipeto.sender

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import dev.swipeto.sender.aim.AimState
import dev.swipeto.sender.aim.Swipe
import dev.swipeto.sender.apps.BubbleState
import dev.swipeto.sender.apps.RemoteActions
import dev.swipeto.sender.apps.RemoteSession
import dev.swipeto.sender.apps.SwipeBubble
import dev.swipeto.sender.data.EventLog
import dev.swipeto.sender.gallery.PhotoIndex
import dev.swipeto.sender.gallery.PhotoMatcher
import dev.swipeto.sender.gallery.ScreenGrab
import dev.swipeto.sender.gallery.grid
import dev.swipeto.sender.handoff.LinkState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Swiping from other apps (Phase 5B). A foreground service, so the system does not freeze SwipeTo while
 * Gallery or YouTube is in front; it shows the swipe bubble over them when the phone is raised toward
 * a screen, and keeps a quiet notification with the state (and Bring back while a screen plays).
 * All the work is done by the app-wide [MainViewModel].
 */
class SwipeToService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val engine get() = (application as SwipeToApp).engine
    private lateinit var bubble: SwipeBubble
    private lateinit var remote: RemoteSession
    private lateinit var notifications: NotificationManager

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = this
        notifications = getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, "Ready to send", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shown while SwipeTo can send what other apps play to a screen."
            },
        )
        startForegroundCompat(notification("Ready to send to a screen"))
        remote = RemoteSession(this, object : RemoteActions {
            override fun setPlaying(play: Boolean) = engine.setRemotePlaying(play)
            override fun seekTo(positionMs: Long) = engine.seekTo(positionMs)
            override fun skip(deltaMs: Long) = engine.skip(deltaMs)
            override fun bringBack() {
                engine.bringBack()
            }
            override fun stopOnScreen() = engine.stopOnScreen()
            override fun page(step: Int) = engine.pageRemote(step)
            override fun setVolume(level: Int) = engine.setVolume(level)
        })
        bubble = SwipeBubble(
            this,
            engine.swipes,
            onSwipe = { swipe ->
                scope.launch {
                    when {
                        // Gallery doesn't say which photo is open: recognise it on screen (never a guess).
                        swipe == Swipe.UP && picking != null -> startPhotoMatch()
                        swipe == Swipe.UP && bubble.showing is BubbleState.Hint ->
                            android.widget.Toast.makeText(this@SwipeToService, "${engine.shareHint()?.appLabel ?: "This app"} doesn't say what it shows. Tap its Share button, then ${aimName()}.", android.widget.Toast.LENGTH_LONG).show()
                        swipe == Swipe.UP -> engine.swipeUpFromAnywhere()
                        swipe == Swipe.DOWN && engine.link.value is LinkState.Remote -> engine.bringBack()
                        swipe == Swipe.LEFT || swipe == Swipe.RIGHT -> engine.onSwipe(swipe)
                    }
                }
            },
            onTap = { if (engine.link.value is LinkState.Remote) openApp() },
            onPick = { index -> scope.launch { pick(index) } },
        )
        scope.launch {
            // Which app is in front: over a gallery, a raise offers the newest photos and videos.
            while (true) {
                engine.setForegroundApp(engine.foregroundApp.current())
                kotlinx.coroutines.delay(FOREGROUND_POLL_MS)
            }
        }
        scope.launch {
            combine(engine.external, engine.aimState, engine.link, engine.galleryOpen, pickTick) { external, aim, link, gallery, _ ->
                arrayOf(external, aim, link, gallery)
            }.collect { values ->
                val external = values[0] as Source?
                val aim = values[1] as AimState
                val link = values[2] as LinkState
                val gallery = values[3] as Boolean
                if (link is LinkState.Idle && gallery && external == null && aim is AimState.Targeted && picking == null && !matching) startPicking(aim.target.name)
                if (link !is LinkState.Idle || !gallery) picking = null
                val pickNow = picking
                val album = link is LinkState.Remote && engine.album.value?.isAlbum == true && link.kind == dev.swipeto.protocol.MediaKind.IMAGE
                val state = when {
                    link is LinkState.Remote && engine.handedFromOtherApp && onScreenFresh(link) ->
                        BubbleState.OnScreen(link.receiverName, album = album)
                    pickNow != null -> pickNow.second
                    external != null && aim is AimState.Targeted -> BubbleState.Aiming(aim.target.name, aim.verified)
                    external == null && aim is AimState.Targeted && (engine.shareHint() != null || engine.browserOpen.value) ->
                        BubbleState.Hint(aim.target.name, "To send this to ${aim.target.name}: tap Share → ${aim.target.name}")
                    external != null && aim is AimState.Searching -> BubbleState.Aiming(null, false)
                    else -> BubbleState.Hidden
                }
                bubble.show(state)
                // While a screen plays, the phone's standard media controls work it.
                remote.update(link as? LinkState.Remote, album)
                notifications.notify(
                    ID,
                    if (link is LinkState.Remote) {
                        remote.notification(base(), link, album) { name -> action(name, name.hashCode()) }
                    } else {
                        notification(
                            if (external != null) "${external.item.title}: lift the phone toward a screen to send it" else "Ready to send to a screen",
                        )
                    },
                )
            }
        }
        scope.launch {
            // Felt, not seen: SwipeTo's own screen isn't up to play these while another app is in front.
            if (Build.VERSION.SDK_INT < 31) return@launch
            val vibrator = getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
            engine.haptics.collect { haptic ->
                if (engine.external.value == null && !engine.handedFromOtherApp) return@collect
                val effect = when (haptic) {
                    Haptic.TARGET_LOCKED -> android.os.VibrationEffect.EFFECT_TICK
                    Haptic.SENT -> android.os.VibrationEffect.EFFECT_HEAVY_CLICK
                    Haptic.BROUGHT_BACK -> android.os.VibrationEffect.EFFECT_CLICK
                }
                vibrator?.vibrate(android.os.VibrationEffect.createPredefined(effect))
            }
        }
        scope.launch {
            // Refusals and hints while another app is in front: SwipeTo's own screen can't show them.
            kotlinx.coroutines.flow.merge(engine.notices, engine.hints).collect { text ->
                if (!engine.inFront) android.widget.Toast.makeText(this@SwipeToService, text, android.widget.Toast.LENGTH_LONG).show()
            }
        }
        EventLog.i("background service started (bubble ${if (bubble.canShow) "allowed" else "NOT allowed: no overlay permission"})")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val name = intent?.action ?: return START_STICKY
        if (remote.handle(name)) return START_STICKY
        when (name) {
            ACTION_STOP -> {
                engine.settings.setOtherApps(false)
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        if (running === this) running = null
        bubble.remove()
        remote.update(null)
        scope.cancel()
        EventLog.i("background service stopped")
        super.onDestroy()
    }

    /** What the "On Laptop" bubble last showed, and until when: it gives way after a while (the notification stays). */
    private var onScreenKey: String? = null
    private var onScreenUntil = 0L

    /** The bubble shows for [ON_SCREEN_SHOWN_MS] after each new item on the screen, then hides, so it doesn't sit over other apps. */
    private fun onScreenFresh(remote: LinkState.Remote): Boolean {
        val key = "${remote.receiverName}|${remote.title}"
        if (key != onScreenKey) {
            onScreenKey = key
            onScreenUntil = System.currentTimeMillis() + ON_SCREEN_SHOWN_MS
            scope.launch {
                kotlinx.coroutines.delay(ON_SCREEN_SHOWN_MS + 50)
                pickTick.value++
            }
        }
        return System.currentTimeMillis() < onScreenUntil
    }

    private fun aimName(): String = (engine.aimState.value as? AimState.Targeted)?.target?.name ?: "SwipeTo"

    /** The newest photos and videos on offer over Gallery, and the bubble showing them; null when not picking. */
    private var picking: Pair<List<PickedItem>, BubbleState.Pick>? = null
    private val pickTick = kotlinx.coroutines.flow.MutableStateFlow(0)

    private suspend fun startPicking(screen: String) {
        val items = kotlinx.coroutines.withContext(Dispatchers.IO) { engine.recentMedia.newest() }
        if (items.isEmpty()) {
            EventLog.i("gallery raise: no photos or videos readable (permission?)")
            return
        }
        val thumbs = kotlinx.coroutines.withContext(Dispatchers.IO) { items.map { engine.recentMedia.thumbnail(it, THUMB_PX) } }
        val videos = items.indices.filter { items[it].kind == dev.swipeto.protocol.MediaKind.VIDEO }.toSet()
        val state = BubbleState.Pick(screen, thumbs, videos)
        picking = items to state
        EventLog.i("gallery raise: offering ${items.size} newest items")
        // Stays a while after the phone is lowered, so there is time to choose.
        scope.launch {
            kotlinx.coroutines.delay(PICK_SHOWN_MS)
            if (picking?.second === state) {
                picking = null
                pickTick.value++
            }
        }
    }

    private suspend fun pick(index: Int) {
        val (items, _) = picking ?: return
        picking = null
        pickTick.value++
        engine.sendFromGallery(items, index)
    }

    private val photoIndex by lazy { PhotoIndex(this) }
    @Volatile private var matching = false
    private var prints: kotlinx.coroutines.Deferred<Map<Long, dev.swipeto.sender.gallery.Fingerprint>>? = null

    /** Swipe up over Gallery: ask for one screen frame, to recognise the photo being viewed. */
    private fun startPhotoMatch() {
        if (matching) return
        matching = true
        picking = null
        pickTick.value++
        prints = scope.async(Dispatchers.Default) { photoIndex.refresh() }
        EventLog.i("gallery swipe: asking to capture one frame")
        startActivity(
            Intent(this, CaptureActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS),
        )
    }

    private fun onConsent(resultCode: Int, data: Intent?) {
        if (resultCode != android.app.Activity.RESULT_OK || data == null) {
            matching = false
            EventLog.i("gallery swipe: capture declined")
            android.widget.Toast.makeText(this, "To send the photo you're viewing, tap Share → ${aimName()}.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        // Capturing needs the service to run as a screen-capture one too, from now until the frame is taken.
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(ID, notification("Recognising the photo…"), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        }
        scope.launch {
            try {
                val frame = ScreenGrab.frame(this@SwipeToService, resultCode, data)
                startForegroundCompat(notification("Ready to send to a screen"))
                val candidates = prints?.await().orEmpty()
                if (frame == null || candidates.isEmpty()) {
                    EventLog.i("gallery swipe: no frame or no photos (${candidates.size})")
                    android.widget.Toast.makeText(this@SwipeToService, "Couldn't see the photo. Tap Share → ${aimName()} instead.", android.widget.Toast.LENGTH_LONG).show()
                    return@launch
                }
                val clock = System.currentTimeMillis()
                val id = kotlinx.coroutines.withContext(Dispatchers.Default) {
                    PhotoMatcher.best(candidates, frame.width, frame.height) { rect -> frame.grid(rect) }.also { frame.recycle() }
                }
                EventLog.i("gallery swipe: matched among ${candidates.size} in ${System.currentTimeMillis() - clock} ms: ${if (id == null) "none" else "found"}")
                if (id == null || !engine.sendGalleryPhoto(id)) {
                    android.widget.Toast.makeText(
                        this@SwipeToService,
                        if (id == null) "Couldn't tell which photo this is. Tap Share → ${aimName()} to send it." else "Couldn't send it. Try again.",
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                }
            } catch (e: Exception) {
                EventLog.i("gallery swipe: capture failed: ${e.message}")
                startForegroundCompat(notification("Ready to send to a screen"))
                android.widget.Toast.makeText(this@SwipeToService, "Couldn't see the photo. Tap Share → ${aimName()} instead.", android.widget.Toast.LENGTH_LONG).show()
            } finally {
                matching = false
            }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(ID, notification)
        }
    }

    private fun base(): Notification.Builder = Notification.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_stat_swipeto)
        .setColor(0xFF00B7FF.toInt())
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        .setOngoing(true)
        .setOnlyAlertOnce(true)

    private fun notification(text: String): Notification = base()
        .setContentTitle("SwipeTo")
        .setContentText(text)
        .addAction(Notification.Action.Builder(null, "Turn off", action(ACTION_STOP, 2)).build())
        .build()

    private fun action(name: String, code: Int) =
        PendingIntent.getService(this, code, Intent(this, SwipeToService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE)

    private fun openApp() = startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    companion object {
        @Volatile private var running: SwipeToService? = null

        /** The answer to Android's capture prompt (from [CaptureActivity]). */
        fun onCaptureConsent(resultCode: Int, data: Intent?) {
            running?.onConsent(resultCode, data)
        }

        private const val CHANNEL = "ready"
        private const val FOREGROUND_POLL_MS = 1_500L
        private const val PICK_SHOWN_MS = 12_000L
        private const val ON_SCREEN_SHOWN_MS = 8_000L
        private const val THUMB_PX = 240
        private const val ID = 1
        private const val ACTION_STOP = "dev.swipeto.sender.STOP"
    }
}
