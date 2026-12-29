# F56 Auto Link 16

Keep USB as the normal display connection. Leave Bluetooth on for music and calls. This build changes the connection to the MINI app on your phone. It leaves the car, Open Headunit, Android Auto and the phone’s audio pairing alone.

**Ignore a frozen or delayed map.** The timer on your phone shows the most recent image call that completed. The car can still show an older image. Use USB for navigation until you have checked the wireless display. Only operate the phone when safely parked.

## Install over v15

1. Park, tap **End session** and install F56AutoLink-v16.apk over v15. Both releases use the same package and signing certificate. Existing settings, including your 1400 × 540 fit and rotary preferences, should carry over.
2. Keep the official MINI app, Open Headunit and Shizuku installed. If needed, start Shizuku in ADB mode and start the Android Auto head unit server. Shizuku grants broad debugging access. Only authorise a build you trust.
3. Plug in a data cable and select File transfer if the phone asks. Start the display with USB selected. Open MINI if the data connection has not started. Tap **Start Self Mode** in the preview if prompted. Select **F56 Auto Link** on the dashboard.
4. The display and controls stay available when the phone locks during an authorised session. Anyone in the car can access the receiver, including calls, messages and routes. End the session before leaving the car.

## Switch or recover while parked

- To switch, tap **Bluetooth** or **USB**. You can keep Self Mode running. If the other connection is missing, Auto Link keeps the current picture and waits for up to 18 seconds. To cancel a pending search, tap the current connection.
- If the connection is missing, the existing **Open MINI** row becomes **Open MINI & retry Bluetooth** or **Open MINI & retry USB**. Tap it, let MINI open, then return to Auto Link. It retries only if the same request still applies. A Bluetooth audio pairing alone does not establish a display connection.
- If MINI offers the new connection but rejects the display session, Auto Link tries to return to the previous connection. Handover can interrupt the picture and dial. You may need to select **F56 Auto Link** in the car again.
- If the link stays stuck, use **Settings → Tools and diagnostics → Reconnect MINI data**. This deliberately releases Auto Link’s display connection and tries again. It does not force-stop MINI, change the phone’s USB mode or switch off Bluetooth. **Restore** brings Open Headunit back to its separate display.
- MINI controls the available data connections. Auto Link cannot force the official app or head unit to start a missing route. A sleeping car, disconnected phone or unavailable app can prevent recovery.

## What happens automatically

Every new session defaults to USB. Once a connection has worked, Auto Link can recover in either direction. It gives the current connection a chance to recover first. A still map, a call covering the screen or a second connection becoming available does not by itself trigger a switch. The app keeps the recovered connection until it fails or you choose a different one. To return from Bluetooth to a working cable, tap **USB**.

The phone shows separate **Phone** and **MINI reply** times. The first measures the age of the receiver image on the Pixel. The second measures time since the latest successful image submission to the MINI service. The app has no independent confirmation of the pixels visible on the dashboard. If the dashboard clock inside Android Auto, location or track is wrong, ignore the picture even if both timers look good.

## Check this build before relying on it

With the car awake and parked, compare the phone and dashboard during a track change. Check that USB stays selected when Bluetooth audio connects. Request Bluetooth without unplugging, then request USB. If MINI offers both routes, check each direction. Test with the phone locked after the picture is current. Check the rotary control, steering wheel media buttons, call audio and microphone. Only while parked, you can also simulate a cable failure by disconnecting USB with Bluetooth available. Check whether the route changes automatically and the dashboard catches up.

If it freezes, compare both timers and open **Settings → Tools and diagnostics** when parked. Record the connection, image reply time, failed checks and last event. No location or track information is needed. Standard phone sharing has separate Android consent and does not provide the private display’s locked controls.

## Choose a dial layout

Choose **Settings → Rotary controller** on the phone. The choice is saved. Both layouts send the v12 previous-item command for anticlockwise button steps.

| Gesture | Fast turn, the default | Three modes |
| --- | --- | --- |
| Turn in Buttons | Move through controls. Two quick notches in one direction switch panels. | Move through controls even on quick turns. |
| Double-press | Toggle Buttons and Cursor | Cycle Buttons → Tabs → Cursor → Buttons |
| Turn in Tabs | Use a quick turn in Buttons | Switch panels left or right |
| Press once in Buttons or Tabs | Select the highlighted control | Select the highlighted control |
| In Cursor | Turn to move horizontally, press to change axis, turn to move vertically, then press to tap | Same |

Double-press within 450 ms without turning in between. A single press waits about 0.46 seconds for a possible second press. In Three modes, the Buttons badge disappears after a moment. The Tabs and Cursor badges remain while selected. A new session starts in Buttons. Select **Fast turn** to restore v12 behaviour. In that layout, lower the flick interval if ordinary turns switch panels. Leave **Legacy forward key** off unless the receiver ignores clockwise steps.

## Connection supervision

Cable owns a single private dashboard service. The Open Headunit session is separate. USB and Bluetooth use the existing local MINI connections on ports 4004 and 4007. A port that accepts a socket is only a candidate. The normal MINI authorisation and app registration still apply. Only a completed version check or image call can mark this binding live. Each binding and image has its own identity. Retired handlers, old service callbacks and late frame results cannot authorise the replacement. Dial input pauses during recovery.

- The main loop checks progress roughly every 500 ms. The car thread, local port checks and version requests run independently. The supervisor makes a version check after about 5.5 seconds of normal operation. Each check has a 3.5 second budget. Two missed checks with no recent successful transfer trigger recovery. A closed service or dead thread can trigger it earlier.
- A blocked image call has a separate timer. On Bluetooth an overdue waiting thread gets one interruption after 3.2 seconds. A write still pending at 6.5 seconds or at least three errors spanning 3.6 seconds can reopen the connection even when the version request works. A stalled image pauses Bluetooth input. The failure criteria require outstanding work or actual failed requests. They do not use an unchanging map as proof of a transport failure.
- After a confirmed loss, the current route gets priority. The alternate becomes eligible after 3 seconds. Two sightings at least 450 ms apart are required, with a 15 second hold after a successful change to avoid rapid switching. Repeated failed registrations back off. Actual handover time depends on MINI and the phone. Cold starts use the selected route. A healthy route performs no background scans for alternatives.
- A manual selection searches for up to 18 seconds while the original connection remains available. If the alternate disappears during the handoff or refuses registration, the previous route is tried again. Switching does not start another Open Headunit session.
- MiniLink requests the existing [MINI companion authorisation service](https://github.com/BimmerGestalt/IDriveConnectKitAndroid) while disconnected. It also sends a package-specific legacy Car API announcement. That interface is deprecated and may be ignored. A broadcast is only a hint to repeat an already pending check. It can never set a host, transport or session state. The optional foreground retry launches the installed MINI app through its ordinary launcher. No direct control of the official app’s serial connection is assumed.

## How Bluetooth display updates work

The phone sends independent JPEG images through the original MINI image model. Only one image per connection may be in flight. The app selects the current transport, keeps the original dimensions and tracks how long the car service takes to accept an image. Picture.java keeps a single comparison bitmap in memory on Bluetooth. It becomes valid only after a successful submission. On an unchanged screen the receiver path sends one sharper image after settling and refreshes the image approximately every 1.8 seconds, subject to the source freshness check. The optional phone-sharing path refines only when the operating system supplies another image.

- The initial Bluetooth JPEG quality setting is 22. Image size and service time adjust the next setting between 11 and 26. While turning the dial, quality is capped at 15. A stable screen recovers to 30. Fine text may soften in motion. USB retains the provider's quality.
- The board checks the compositor every 65 ms under normal conditions and every 28 ms briefly after a dial input. These are polling intervals, independent of display refresh. While a frame is in transit, the reader continues to take the newest source image. The next submission uses that image. Link changes reset the output gate, and a pending task from a previous route cannot unlock the replacement gate.
- The underlying [display provider](https://github.com/BimmerGestalt/IDriveConnectAddons/blob/main/screen_mirror/src/main/java/io/bimmergestalt/idriveconnectaddons/screenmirror/carapp/CarApp.kt) can require a one-second gap when it receives a moving speed and Android is outside car UI mode. Both frame paths respect this. The MINI may set other limits. No change here can turn the existing serial connection into a Wi-Fi video receiver.
- HeadUnit.java uses only the already negotiated display width, height, interface type and version prefix. It reports a family only when a recognised prefix is present. It does not query identifiers, upload data, write vehicle settings or certify compatibility. No vehicle identifier appears in the readout. The verified manifest requests no Bluetooth, Wi-Fi, microphone or call permissions. The MINI companion app owns the original transport.

### Compression experiment

The native graphics test draws two synthetic maps, with text, streets and a media panel. The day and night scenes are 1400 × 540. The test passes a simulated 345 ms service time for the slow case. Byte counts below are JPEG payloads before transport overhead.

| Scene | Earlier Bluetooth setting | Dial update | Slow connection |
| --- | ---: | ---: | ---: |
| Day | 29,698 | 19,793 | 16,181 |
| Night | 33,982 | 22,325 | 18,376 |

The byte counts come from simulated scenes. Actual frame rate and audio behaviour require hardware checks. Rapidly changing content provides fewer opportunities for repeat suppression.

## What the MINI can send

Apple describes CarPlay touch coordinates in [Developing CarPlay Systems, Part 1](https://developer.apple.com/videos/play/wwdc2016/722/). Auto Link uses a different connection. The [AAIdrive maintainer](https://github.com/BimmerGestalt/AAIdrive/discussions/792) explains the limitation for screen mirroring over Connected Apps. In the [remoting protocol](https://github.com/BimmerGestalt/IDriveConnectKit/blob/main/idriveconnectkit-etch/BMWRemoting.etch) an application receives actions and HMI events. The [list callbacks](https://github.com/BimmerGestalt/IDriveConnectKit/blob/main/core/src/commonMain/kotlin/io/bimmergestalt/idriveconnectkit/rhmi/RHMIActionCallbacks.kt) provide a row and invocation source. No supported phone-side mechanism for getting a raw touch point on the image was identified.

## How this version handles reverse steps

As in v12, Buttons sends Android SOFT_LEFT and SOFT_RIGHT on the dedicated display. In [Open Headunit 4.2.2](https://github.com/andreknieriem/open-headunit/blob/96049381a7450c70efab8110d40a123a143edb40/app/src/main/java/com/andrerinas/openheadunit/aap/AapTransport.kt#L1605-L1613) these become negative and positive unit steps in [ScrollWheelEvent](https://github.com/andreknieriem/open-headunit/blob/96049381a7450c70efab8110d40a123a143edb40/app/src/main/java/com/andrerinas/openheadunit/aap/protocol/messages/ScrollWheelEvent.kt). Each step moves relative to the current Android Auto focus. Button mode has no image recognition or coordinate history. Fast turn uses left or right directional keys for the quick gesture. In Three modes only the Tabs layer uses those directional keys. Buttons skips the fast-turn detector and forwards each accepted wheel step directly. Commands expire if the display or active session changes. The input queue is bounded to avoid applying an old selection to a new screen.

The private car service uses the local MINI data path on port 4004 for USB and 4007 for Bluetooth. Auto Link never turns the Bluetooth radio on or off. A responding TCP port indicates a candidate transport only. A successful handover also requires the car to accept a fresh registration. See [BimmerGestalt's overview of the connection](https://github.com/BimmerGestalt/BclCarLink#bcl-car-link).

## Build and checks

This kit contains the added Java source and a patcher for a specific compiled release. Use the command-line workflow below. See https://github.com/BimmerGestalt/IDriveConnectAddons and the included MIT licence. No third-party build tools or signing keys are included. The original APK supplies the existing support libraries and car resources. Do not overwrite or re-sign your installed original.

On Linux with Java 21, Python 3, unzip and Bash, extract this kit so the scripts are under kit/. From its parent directory obtain these inputs using the filenames below.

- base.apk https://github.com/BimmerGestalt/IDriveConnectAddons/releases/download/latest_build/screen_mirror-release.apk SHA256 38017043f148829026ac514dd67f492d613d6254654b7ccde6b017a197acbf31

- apktool.jar https://github.com/iBotPeaches/Apktool/releases/download/v2.11.1/apktool_2.11.1.jar SHA256 56d59c524fc764263ba8d345754d8daf55b1887818b15cd3b594f555d249e2db

- android.jar https://repo.maven.apache.org/maven2/com/google/android/android/4.1.1.4/android-4.1.1.4.jar SHA256 84072541cbb711eff89f7277100ff854929a446dba7ceb1b195c340e0b4fd3cb

- ecj.jar https://repo.maven.apache.org/maven2/org/eclipse/jdt/ecj/3.37.0/ecj-3.37.0.jar SHA256 cde026ff966b48b5e5f148b6f041ceff3cf4f85cf75155f4ec0f40e4ee14b545

- r8.jar https://dl.google.com/dl/android/maven2/com/android/tools/r8/8.3.37/r8-8.3.37.jar SHA256 59753e70a74f918389cc87f1b7d66b5c0862932559167425708ded159e3de439

- sign.jar https://github.com/patrickfav/uber-apk-signer/releases/download/v1.3.0/uber-apk-signer-1.3.0.jar SHA256 e1299fd6fcf4da527dd53735b56127e8ea922a321128123b9c32d619bba1d835

Run `bash kit/build.sh` in a clean workspace. It recreates unpack/ and produces unsigned lab.apk. The patcher rejects changed release bytes. Sign with your own private keystore using Android apksigner after zipalign, or use uber-apk-signer with your own key. Your rebuild has a different signer and requires removing the previous experimental build first. Place the signed output at lab.apk and decode it with `java -jar apktool.jar d lab.apk -o check`, then run `python3 kit/verify.py`. These are static checks only. Build 16 passed zipalign and v3 signature verification. No physical Pixel or MINI was exercised by the v16 build-verification process. The owner previously tested earlier iterations on his own car.


Extract the platform android.jar as api37.jar from https://dl.google.com/android/repository/platform-37.0_r02.zip before building. Its SHA256 is bf1b4387cc7ca94fc6ef684f040d9d16fbf16248e181819f020736ea2053f177. The older android.jar is a library input for D8 only. The APK targets API 37, minimum 34. The separate display path was designed around Android 17.

The four jars under kit/lib are the classes.jar files extracted from dev.rikka.shizuku modules api, provider, aidl and shared v13.1.5 from https://repo.maven.apache.org/maven2/dev/rikka/shizuku/. The build verifies them against kit/lib.sha256. See Shizuku-LICENSE. The upstream add-on MIT licence is in LICENSE.

## Automated tests

The 83 JUnit tests use Robolectric 4.18.1, Android 17 framework 16653203 and native graphics. In the parent directory use these commands with Java 21, Git, Python 3, curl, unzip and GNU coreutils. Downloaded test dependencies require approximately 700 MB plus overhead.

```sh
git clone https://github.com/Storyyeller/enjarify.git test-adapter
git -C test-adapter checkout 6364dfb30f7862873b84ec5fad1d1286c526ba0b
PYTHONPATH=test-adapter python3 kit/test/kit_models.py
mkdir -p rt fast
(cd rt && python3 ../kit/test/resolve.py)
bash kit/test/run.sh
```

Use the pinned runtime.sha256 to check every runtime file. The optional test resolver downloads third-party dependencies from Google Maven and Maven Central. Test classes do not ship inside the APK. The included test result describes a host simulation with fake task lists, synthetic RGBA frames, an in-process helper substitute and a simulated dashboard. It covers the app UI, rotation recreation, prior fit, rules, missing helper, Android task formatting, app filtering, image conversion, stale output and detach/reattach. It does not exercise physical display composition, remote Shizuku binding, Android shell permissions, live Open Headunit, Bluetooth, USB, actual phone calls or a MINI.

For a static compatibility check, extract the [Open Headunit 4.2.2 source](https://github.com/andreknieriem/open-headunit/archive/refs/tags/v.4.2.2.zip) and run `python3 kit/test/check_receiver.py /path/to/open-headunit-v.4.2.2`. This confirms the six reviewed source files match the pinned revision. It does not test the installed receiver.

The 40-by-40 test simulates 40 forward and 40 reverse turns separated by 240 ms on a locked phone and checks all 80 helper commands in sequence. Tests also cover a direction change within the flick interval, both flick directions, avoiding a false press on cursor entry, disconnecting before command delivery, and retaining the same display across a simulated change of car connection. See test/result.txt for the exact build digest and results.

The model adapter is a test-only translation of 135 classes from the pinned base application. It lets the tests load the actual dashboard XML and exercise the in-memory controller list, focus and command models. Neither that adapter nor the conversion tool is included in the release. The tests cannot measure sensor input or BMW/MINI display behaviour. The screenshots under test/ are phone UI renders from the simulated framework.


Additional checks cover rapid forward and reverse turns, both tab directions, each double-press transition, stale registrations, display permissions, the raw image model’s minimum interval, dropped frames, USB selection, transport changes, hidden projection windows and Bluetooth compression. Tests also cover retaining only recognised head unit labels and discarding obsolete touch selections. The original controller list is exercised twice across a simulated reconnect. The real phone and head unit may still drop or coalesce events.

The v16 test suite simulates bidirectional handovers, reconnect after a long sleep, disappearing ports, a failed manual change, stale binding identities, a late answer after focus loss, independent preview and service timers, a waiting Bluetooth write, and foreground retry on return from MINI. It checks the outbound legacy message using the pinned adapter. The official MINI app is absent from this simulation. The test does not demonstrate receipt of that message or the ability to create an unavailable transport.
