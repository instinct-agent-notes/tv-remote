# Version 1 layout (approved) and what each control does

One screen, black background, yellow #FFC400 accents, icons only, English UI.

Top bar
- power (left), "TCL TV" with a green connected dot (centre), settings gear (right)

Media row: five round buttons — previous, rewind, play/pause (yellow), fast-forward, next

D-pad: large circle, thin yellow ring, four chevrons, big yellow OK

Pager: two page dots — page one D-pad, page two the single touch page
- touch page: one mode only (mouse and screen pad merged). Fingers move, the TV's selection moves.

Bottom
- CH pill (left, vertical): up, "CH", down
- 2x3 grid of round buttons: home, menu, keyboard / back, microphone, mute
- VOL pill (right, vertical): plus, "VOL", live level, minus

# What each control really sends

| Control | Key / mechanism | Notes |
|---|---|---|
| power | KEYCODE_POWER 26 | needs the POWER feature (requested). Power on only works while the TV's remote service is reachable in standby. |
| previous / next | 88 / 87 | ordinary media keys, go to the foreground app |
| rewind / fast-forward | 89 / 90 | same |
| play/pause | 85 | same |
| D-pad + OK | 19-23 | focus movement, not a pointer |
| back / home / menu | 4 / 3 / 82 | |
| keyboard | IME feature (messages 20-24) | v1 has IME switched off; the button is a placeholder until that is wired |
| microphone | voice session (KEYCODE_SEARCH 84 then streamed PCM, message 30-32) | not a single key; real work, not in v1 |
| mute | KEYCODE_MUTE 164, or ADJUST_VOLUME_LEVEL control 2 | the adjust message needs the current audio device id from the TV's volume message |
| CH up / down | 166 / 167 | |
| VOL + / - | 24 / 25, or ADJUST_VOLUME_LEVEL control 0/1 | VOL pill shows the level the TV pushes |
| touch page | D-pad key steps from finger movement | no pointer exists in the protocol |

# Pointer: the protocol cannot do it

Checked against remotemessage.proto (androidtvremote2) and PROTOCOL.md from a static analysis of the
Android TV Remote Service 7.00 build plus live tests on Android TV 14. There is no touch, pointer or
cursor message on either port. The only motion input is MOTION_INJECT (field 11, eight gamepad axis
floats, gamepad feature 256), which drives gamepad axes and does not move the TV's focus or draw a
cursor.

A real cursor therefore needs one of:
1. ADB over the network (`input tap/swipe/motionevent`, or `input keyevent`), which still does not draw
   a pointer but does let us tap arbitrary coordinates; needs network debugging enabled once.
2. A companion app on the TV that holds INJECT_EVENTS or an accessibility service.
3. The app he already uses is moving the focus ring (what the Google TV app's touchpad does), not a
   cursor.

The optional ADB mode stays behind a switch and is not enabled in v1.

# The ZEUS cursor, checked

He mentioned an app whose remote moves a real cursor. ZEUS is two apps: "Internet Web Browser - ZEUS"
(com.goodtoolapps.zeus, the TV browser) and "Remote for Android TV - ZEUS"
(com.goodtoolapps.zeusremote, the phone remote, 100K+ installs, ZIBX Digital UG).

The remote's own Play listing says: "Simple control via D-pad or swipe", and then "Install our
Android TV Browser ZEUS to access all features: Mouse control via touchpad, easy text input using the
smartphone keyboard, simple video control via slider". Setup is: same Wi-Fi, no VPN, search for the TV
and connect. No developer options, no ADB, no pairing code.

So the cursor he saw is drawn by the ZEUS browser on the TV and fed by ZEUS's own remote channel. It is
a companion-app cursor, not a system cursor. Outside that browser there is nothing on the TV to move:
Android TV has no pointer layer a third-party phone app can drive. Our touch page stays focus-based,
and a real cursor would need either a companion app on the TV or ADB (coordinates only, still no drawn
pointer).

# Follow-up: package com.internet.tvbrowser ("Browser")

Publisher page is internet-browser.com, which is the same developer site listed on "Remote for Android TV -
ZEUS" (ZIBX Digital UG). https://internet-browser.com/remote redirects to the ZEUS remote listing. So the
"Browser" app and ZEUS are sibling products from one publisher, and the phone remote is the same app.

The browser's own site says: "Your phone is the keyboard. Type addresses and search terms on your
smartphone, scroll, zoom and control videos", and its Play listing only claims the browser is "optimised
for TV control" - no mouse, no cursor mentioned. The remote's listing is the one that offers "Mouse control
via touchpad", and only "Install our Android TV Browser ZEUS to access all features".

Conclusion: the cursor is drawn by their browser on the TV and moved by their phone app over their own
channel. It exists inside their app, not on Android TV. Nothing changes for our app: we cannot draw a
cursor on the TV from the phone through the remote protocol. If he wants that exact feel, it takes a
companion app on the TV (a pointer overlay), which is a second deliverable and needs side-loading.
