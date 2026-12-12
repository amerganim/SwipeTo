# SwipeTo

Watching a video or looking at photos on your phone? **Lift the phone toward a nearby screen and swipe up.**
The screen continues at the same second, and your phone becomes the remote. Swipe down (or tap *Bring back*)
and it continues on the phone where the screen was.

SwipeTo is a **live handoff**, not screen mirroring: the screen plays the media itself, at full quality, while
your phone is free. It is an **open protocol** ([`docs/protocol.md`](docs/protocol.md)) with reference apps: an
Android phone app that sends, and a Windows app that receives. Everything stays on your home Wi-Fi.

- [Download and run (no building)](#download-and-run-no-building)
- [What works today](#what-works-today)
- [How it works, step by step](#how-it-works-step-by-step)
- [Run it on your own phone and PC](#run-it-on-your-own-phone-and-pc)
- [Phones, PCs and TVs: every combination](#phones-pcs-and-tvs-every-combination)
- [For developers](#for-developers)

## Download and run (no building)

Ready-made downloads are on the [**Releases page**](https://github.com/amerganim/SwipeTo/releases/latest):

| For | File | Then |
|---|---|---|
| Windows 10 (1809+) / 11 PC, Intel or AMD | `SwipeTo-Receiver-win-x64.zip` | Unzip, double-click `SwipeTo.Receiver.exe` |
| Windows on ARM (Surface Pro X, Snapdragon laptops) | `SwipeTo-Receiver-win-arm64.zip` | Same |
| Android 8.0+ phone | `SwipeTo.apk` | Open it on the phone to install |

**PC:** nothing to install; the folder carries everything it needs. If Windows says *"Windows protected your
PC"*, click **More info → Run anyway** (the preview isn't signed with a paid certificate yet). In the setup window,
name the screen and click **Allow on private networks…**. SwipeTo then lives in the tray, next to the clock.

**Phone:** download `SwipeTo.apk` on the phone (or copy it over) and open it. Android asks once to allow installing
apps from your browser or file manager: allow it. Open SwipeTo, follow the short walkthrough, pick a video, tap
**Send** next to your PC and type the 6-digit code the PC shows. Then, for sending from Gallery and YouTube, open
**Settings → Swipe from other apps** and tap each *Allow* button.

Phone and PC must be on the **same Wi-Fi** (not a guest network). The steps below explain building it yourself.

## What works today

| You are watching on the phone… | How to send it | On the screen |
|---|---|---|
| A video in SwipeTo's own player | Lift toward the screen, swipe up | Plays at the same second; the phone is the remote |
| A video in the phone's Gallery, full screen | Lift toward the screen, swipe up on the SwipeTo bubble | Same |
| A photo in Gallery | **Share → Laptop** (your screen's name) | Shows that photo; *Next / Previous* page through the album |
| A YouTube video | **Share → Laptop** once; after that a lift and swipe works too | Opens in YouTube's own player at the same second; full remote control |
| A video or page in a browser | **Share → Laptop** | Opens in the screen's browser |

Why some things need *Share*: Android never tells one app which photo or web page another app is showing
(a privacy rule). Video players do say *that* something is playing and *where*, which is what lets a plain
swipe work for them. Share is how you tell SwipeTo exactly what you mean.

## How it works, step by step

### 1. The screen announces itself
The Windows app runs in the tray. It announces itself on the Wi-Fi with mDNS (`_swipeto._tcp`), the same way
printers and Chromecasts are found, and listens for phones on a WebSocket (port 48620).

### 2. Pair once
The first time, you tap **Send** next to the screen in the phone app. The screen shows a **6-digit code**; you
type it on the phone. Both keep a secret token from then on, so this phone is trusted and no other phone can
send to the screen without its own code. You can revoke phones in the screen's Settings.

### 3. Watch
You play a video on the phone: in SwipeTo, in Gallery, in YouTube. SwipeTo notices it from Android's media
controls (with your permission): which app, what title, what position. For the phone's own files it finds the
exact file. Quietly, it also asks the screen you used last to **prepare** that video in the background,
hidden and silent, so a later swipe starts instantly (13 ms median in our tests, instead of ~3 s).

### 4. Lift toward the screen
The phone's motion sensors notice the lift (the phone tilts from your lap toward the screen). The compass says
which way you are facing; with several screens, the camera can read a small QR code that each screen shows
while it glows. The screen you point at **glows at its edges**, and the phone vibrates. Over other apps, a
small **SwipeTo bubble** appears.

### 5. Swipe up
SwipeTo hands the screen a *reference*, never a copy:
- **Your own video or photo**: the phone serves the file itself over Wi-Fi (a private link only that screen
  can use, valid only for this handoff). The screen reads it as it plays; nothing is uploaded anywhere.
- **YouTube**: just the video's id and the position. The screen opens it in YouTube's official player.
- **A web page**: just its address. The screen opens it in its browser.

The phone keeps playing until the screen actually shows the picture, then pauses, so there is no gap.

### 6. The phone is the remote
*"Playing on Laptop"* appears in your notification shade and on the lock screen: play/pause, a seek bar,
±10 s, Next/Previous for photos, **Bring back** and **Stop**. Every second the screen reports where it is.

### 7. Bring it back
Swipe down (or tap *Bring back*). The screen tells the phone exactly where it stopped, and the phone continues
from there, in the app you were using.

### If the Wi-Fi drops
The screen keeps playing. The phone reconnects for up to 20 seconds and picks the same video up again without
restarting it. If the phone doesn't come back, the screen shows a notice and you can close it with Esc.

```mermaid
sequenceDiagram
    participant P as Phone
    participant S as Screen (PC / TV)
    S-->>P: mDNS: "Laptop is here"
    P->>S: pair (once): 6-digit code → trust token
    Note over P: you watch a video
    P->>S: prepare (load it hidden, in step)
    Note over P: you lift toward the screen
    P->>S: aim_start → screen glows
    Note over P: you swipe up
    P->>S: handoff {media, position, playing}
    S-->>P: handoff_ack, then state every second
    Note over P: phone pauses when frames show
    P->>S: control (pause, seek…)
    P->>S: pullback_request (swipe down)
    S-->>P: pullback {position} → phone continues there
```

## Run it on your own phone and PC

You need: an **Android phone** (Android 8.0 or newer) and a **Windows 10 (1809+) or 11 PC**, on the **same
Wi-Fi**. Guest networks often keep devices apart; use your normal home network. Any number of phones can pair
with any number of screens.

> Until the open pull requests are merged into `main`, the newest code is on the branches
> `windows/phase-5b` (PC) and `android/phase-5b` (phone).

Or skip building: see [Download and run](#download-and-run-no-building).

### On each PC (the screen)

1. **Build** it once, on a PC with the [.NET 8 SDK](https://dotnet.microsoft.com/download):
   ```
   git clone https://github.com/amerganim/SwipeTo.git
   cd SwipeTo
   git checkout windows/phase-5b
   dotnet publish receivers/windows/SwipeTo.Receiver.Windows/SwipeTo.Receiver.Windows.csproj -c Release -r win-x64 -p:Platform=x64 -o SwipeTo-Receiver
   ```
   (For Windows on ARM: `-r win-arm64 -p:Platform=ARM64`.)
2. **Copy** the `SwipeTo-Receiver` folder (about 140 MB) to every PC you want as a screen: USB stick, network
   share, zip. Nothing needs to be installed: it carries its own runtime.
3. **Start** `SwipeTo.Receiver.exe`. The first run shows a short setup:
   - give the screen a name (this is what phones show, e.g. *Living room PC*);
   - **Allow on private networks…** (one administrator prompt), so phones can reach it;
   - optionally *Start SwipeTo when I sign in*.
4. It lives in the tray (the **S** icon). Settings: name, trusted phones (revoke), and an optional
   **YouTube API key** (only needed to send YouTube videos *without* sharing them first; the Settings window says
   how to get one).

### On each phone

1. **Build** the app once, with Android Studio or the command line (needs JDK 17+, e.g. Android Studio's):
   ```
   git checkout android/phase-5b
   cd senders/android
   gradlew assembleDebug
   ```
   The app is `senders/android/app/build/outputs/apk/debug/app-debug.apk`.
2. **Install** it on each phone, either:
   - over USB: turn on *Developer options → USB debugging*, then `adb install -r app-debug.apk`; or
   - copy the APK to the phone and open it; allow *Install unknown apps* for your file manager when asked.
3. **Open SwipeTo** once: a short walkthrough explains the gestures.
4. **Pair**: pick a video, tap **Send** next to your screen, type the 6-digit code it shows.
5. For sending from other apps, open **Settings → Swipe from other apps** and grant, each with its own button
   and explanation:

   | Permission | Why |
   |---|---|
   | Notification access | to see which app plays what and where (Android's media controls); notifications are never read |
   | Photos and videos | to find the file another app plays, and send it |
   | Display over other apps | for the swipe bubble over Gallery or YouTube |
   | Notifications | for the *Playing on Laptop* remote |
   | Usage access (optional) | to know Gallery or a browser is open, so a lift can offer photos or explain Share |

### If something doesn't work

| Symptom | Fix |
|---|---|
| The phone doesn't list the PC | Same Wi-Fi (not a guest network)? Receiver running (tray icon)? Allowed on private networks? Windows network set to *Private*? |
| Lift does nothing over other apps | Grant the permissions above; keep *Swipe from other apps* on; SwipeTo must not be restricted in battery settings |
| YouTube: "needs the video's link" | Share the video once (Share → Laptop), or add a YouTube API key in the PC's Settings |
| Photo: the wrong photo | Use Share → Laptop: Android doesn't tell other apps which photo is open |

## Phones, PCs and TVs: every combination

The protocol does not care what the devices are. Any **sender** (the device you hold) can hand off to any
**receiver** (the screen), as long as each runs a SwipeTo app that speaks the protocol. So "every combination"
means: one sender app per platform you hold, and one receiver app per kind of screen.

| Sender ↓ / Receiver → | Windows PC | Mac | Android TV / Google TV / Fire TV | Tizen TV | webOS TV | Any TV with a browser | Any DLNA TV |
|---|---|---|---|---|---|---|---|
| **Android phone** | ✅ works now | planned | planned | planned (Phase 6) | possible | possible | possible, no TV app |
| **Windows PC** | (pointless) | possible | possible | possible | possible | possible | possible |
| **iPhone** | planned (Phase 7) | planned | planned | planned | possible | possible | possible |
| **Mac** | possible | (pointless) | possible | possible | possible | possible | possible |

### What app each device needs

| Device | App to build | Built with | Status |
|---|---|---|---|
| Android phone (sender) | SwipeTo app | Kotlin, Jetpack Compose, `shared/kotlin` protocol library | ✅ done |
| Windows PC (receiver) | Tray app with full-screen player | C#, WinUI 3, `shared/dotnet` protocol library | ✅ done |
| Android TV, Google TV, Fire TV (receiver) | TV app (leanback launcher) | Kotlin: reuses the phone's protocol library and ExoPlayer | planned: the most reuse of all |
| Tizen TV (receiver) | TV web app or Tizen .NET app | JavaScript (or C# with the existing .NET library) | Phase 6 |
| webOS TV (receiver) | webOS web app | JavaScript | possible |
| Any TV or monitor with a browser (receiver) | a receiver web page, opened once on the TV | JavaScript | possible |
| TVs with no apps at all (receiver) | none: the **phone** drives the TV through DLNA / UPnP, which most smart TVs already speak | Kotlin, on the phone | possible; no glow and coarser remote, but zero setup on the TV |
| Windows PC (sender) | tray app + hotkey ("send what I'm watching to the TV"); Windows also exposes what plays (media sessions), like Android | C#: the sender side already exists in `shared/dotnet` (`SenderClient`, used by the mock sender) | possible, quick |
| iPhone (sender) | app + Share extension: iOS lets no app see what others play, so on iPhone it's Share → TV | Swift; a Swift protocol library to write | Phase 7 |
| Mac (sender / receiver) | menu-bar app | Swift (same library as iPhone) | planned |

### Phone → TV
Yes. Three ways, from best to most universal:
1. **A SwipeTo TV app** (Android TV / Google TV / Fire TV / Tizen / webOS): the full experience: glow, instant
   start, remote, bring back. Android TV is the quickest, since it reuses the phone app's code.
2. **A receiver web page** on a TV with a browser: open it once and leave it open; it plays your phone's videos
   and opens YouTube in the TV's browser.
3. **No TV app at all**: most smart TVs accept a video link over **DLNA**. The phone app can send its own
   videos and photos straight to such a TV and control play/pause/seek. No glow or QR pointing (the TV can't
   draw them), but nothing to install on the TV.

A TV stick (Google TV, Fire TV) turns any TV with HDMI into option 1. A PC plugged into a TV already works today.

### Windows → TV
Yes, with a **Windows sender app**: a tray app that sees what plays on the PC (Windows media sessions, like
Android's) and sends it with a hotkey or tray menu ("Send to Living room TV"). There is no lift gesture on a
laptop, so a hotkey replaces it; everything else (handoff, remote, bring back) is the same protocol, and the
sender code already exists in `shared/dotnet` for the mock sender.

### What every new app must do
- Speak protocol v1 exactly ([`docs/protocol.md`](docs/protocol.md)) and pass the shared test vectors in
  [`docs/test-vectors`](docs/test-vectors). New languages (JavaScript for web TVs, Swift for Apple) each need
  a protocol library that passes them, as the C# and Kotlin ones do.
- Pair with a 6-digit code before accepting anything; local network only; never re-stream third-party media
  (YouTube and others are opened by reference, in their own player).

## For developers

| Folder | What |
|---|---|
| [`docs/`](docs) | Protocol spec, JSON schemas, test vectors, demo script |
| [`shared/dotnet`](shared/dotnet) | C# protocol library, receiver host and sender client |
| [`shared/kotlin`](shared/kotlin) | Kotlin protocol library |
| [`receivers/windows`](receivers/windows) | Windows receiver (WinUI 3) — [README](receivers/windows/README.md) |
| [`senders/android`](senders/android) | Android sender (Kotlin, Compose) — [README](senders/android/README.md) |
| [`tools/`](tools) | Mock sender and mock receiver: test either side without the other |

Build plan: [`PLAN.md`](PLAN.md) · Rules for contributors (and AI assistants): [`CLAUDE.md`](CLAUDE.md)

### Branches and status

Each phase lands through its own pull request; platform work is on `windows/*` and `android/*` branches,
platform-neutral work on `phase-N/*`.

| Phase | Goal | State |
|---|---|---|
| 0 | Protocol spec | done |
| 1 | Shared protocol libraries, mock tools | accepted |
| 2 | Windows receiver | accepted |
| 3 | Android sender | accepted |
| 4 | Lift-to-aim, camera targeting, swipes | accepted |
| 5 | Photos, instant start, resilience, onboarding | accepted |
| 5B | Other apps: Gallery, YouTube, browsers, Share | in review (#11, #12, #13) |
| 6 | Tizen TV receiver | next |
| 7 | iPhone sender | later |

SwipeTo is open source. It never routes media through a cloud service; the only internet call is the optional
YouTube search on the screen (title and channel only, with your own API key).
