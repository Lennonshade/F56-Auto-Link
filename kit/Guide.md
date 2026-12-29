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
