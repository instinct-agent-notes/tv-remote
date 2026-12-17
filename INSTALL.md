# TV Remote: install and pairing guide

**If you are coming from an earlier build: uninstall the old app first, then install this one and pair
the TV again.** The app identity changed in 1.2.1, so this build cannot install over the old one and
the old pairing does not carry across.

A phone remote for Android TV / Google TV sets (TCL Google TV included). Black and yellow, one screen.

## What you need
- An Android phone, Android 7.0 or newer.
- A Google TV or Android TV set on the same Wi-Fi as the phone.
- No VPN on the phone while pairing or using the remote (a VPN hides the local network).
- The TV awake when you pair. Later, the remote reaches it while it is in standby.

This does not work with Roku TVs, Samsung Tizen, LG webOS or Fire TV. The app says so instead of
failing silently: if a device answers on the network but is not an Android TV, you get a clear message.

## Install
1. Copy `tvremote-release.apk` to the phone.
2. Open it. Android asks to allow installs from this source; allow it for the app you are installing from.
3. Open **TV Remote**.

`tvremote-debug.apk` is the same app signed with a debug key, for testing. Use the release one.

Version 1.2.1 targets Android 15 (targetSdk 35) and installs on Android 7.0 and newer. It is a fresh
install under its own package name and signing key; uninstall any earlier build before installing it.

If Play Protect still shows a warning, it is the normal one for an app that does not come from the Play
Store (unknown developer), not the "built for an older Android version" warning the 1.0 build got. Tap
"More details" and then "Install anyway".

## What the top of the screen tells you
The app always opens on the remote, whether or not a TV is paired and whether or not there is a
network. If you have paired a TV before, it reconnects to that TV on its own.

- The dot next to the TV name is green when the remote is connected and keys will be sent, orange
  while it is trying or the TV is not answering yet, red when the attempt failed, and grey when no TV
  is paired.
- Tap the TV name to open the list of TVs you have paired, switch to another one, or pair a new one.
- If the phone has no internet connection at all, a thin red strip appears along the very top. The
  remote talks to the TV over your Wi-Fi rather than the internet, so the strip is a hint about the
  network, not a diagnosis: if the TV is on the same Wi-Fi, the remote can still work.

## Pair
1. Make sure the phone and the TV are on the same Wi-Fi, and turn off any VPN.
2. Open the app. It lists the TVs it finds on the network (mDNS, the same discovery the Google TV app uses).
   If yours does not appear, type the TV's IP address instead. You can read the IP in the TV's
   Settings > Network.
   The scan is bounded: if nothing turns up after about ten seconds, the spinner is replaced by a
   "No TVs found" card with "Scan again" and "Enter the TV's IP address" buttons. The scan keeps
   running underneath, so a TV that appears late still shows up.
3. Tap your TV. The app checks that it really is an Android TV.
4. A six-character code appears on the TV screen. Type it in the app and tap Pair.
   - The first two characters are a checksum, so a typo is caught before anything is sent.
   - Five wrong attempts make the TV wait 30 seconds before it accepts another pairing.
5. Once paired, the phone keeps a certificate that the TV remembers. You will not pair again unless you
   clear the TV's remote service data or uninstall the app.

## The screen
- Top: power, the TV's name with a green dot when connected, settings.
- Media row: previous, rewind, play/pause (yellow), fast-forward, next.
- Page one: the D-pad with OK in the middle. Page two: the touch page. Swipe sideways or use the dots.
- Bottom: CH pill, a grid (home, menu, keyboard / back, microphone, mute), VOL pill with the live level.
- The keyboard key opens **Type to the TV**, a sheet with one text box that types straight into the
  text field on the TV. The microphone key dictates with the phone's speech recognition and sends the
  words to that same field.

## Settings
The gear opens the settings screen: five groups of cards, for appearance, the keyboard and voice, power
on, what the remote shows, and the TV. The arrow at the top left and the phone's back gesture both return
to the remote.

- Theme: Dark or Light. The accent colour is a separate choice.
- Accent: yellow, green or red, or any colour at all through the picker (the droplet at the end of
  the row). On the Light theme a very light accent is darkened just enough to stay visible, so the
  hue you pick is kept but it always reads against the background.
- Font: Inter, Poppins, Rubik, Space Grotesk, Cairo or IBM Plex Sans Arabic.
- Buttons per row: 3, 4, 5 or 6.
- Button size: small, medium or large. It scales the bottom buttons, the media row and the two
  pills. On a narrow screen or with both pills showing, the size is capped by what actually fits, so
  nothing is ever clipped.
- Show or hide parts of the screen: the media row, the channel pill, the volume pill, the page dots,
  the status line.
- Keyboard and voice: Type on the TV (on), Open the keyboard automatically (on), Voice sends
  automatically (off), and Voice language, which is the phone's language because dictation uses the
  phone's speech recognition.
- Power on: Wake on LAN (on), the TV's MAC address, and Wake when the app opens (off).

## What each button really does
| Button | What happens |
|---|---|
| power, home, back, menu, D-pad, OK, mute, CH, VOL, media keys | Ordinary Android TV key codes. The TV applies them to whatever is in front. |
| VOL pill level | The TV pushes its volume state, so the number is real, not guessed. |
| keyboard | Opens Type to the TV. Whatever you type goes into the text field that is open on the TV, replacing what is there. If no field is open, the sheet says so and keeps your text until one opens. |
| microphone | Dictates with the phone's speech recognition and sends the text to the TV's text field. The TV's own voice search needs a streamed audio session, which this app does not use. |
| power (TV asleep) | Sends a wake-on-LAN packet when the TV's MAC is known and the phone is on the TV's network, then waits about 18 seconds for the TV to answer. Otherwise it sends the power key. |
| touch page | Moves the TV's selection with D-pad steps. The protocol has no pointer or cursor message, so there is no cursor to move. |

About the cursor: an app like ZEUS draws its own mouse cursor inside its own TV app, over its own
connection. That is a cursor inside that app, not a system cursor. No phone app can draw a cursor on
Android TV through the remote protocol.

## Keys that may do nothing on Google TV
Menu, channel up and channel down are standard Android TV key codes and the app sends them as such.
Google TV itself has no channel list, so CH only does something inside an app that handles it (a live TV
or IPTV app). Menu is likewise up to the app in front, and several Google TV apps ignore it.

If a key does nothing on your set, open Diagnostics from the settings gear, tap "Test keys", and share the
log: it records every message the app sent and anything the TV answered, which is what tells us whether the
TV ignored the key or never received it.

## On a Google TV set running Android 14
- The remote protocol is served by the system app **Android TV Remote Service**. It is present on Google
  TV 14 sets, including TCL's. Nothing needs to be installed on the TV.
- The code appears only after the phone starts pairing, and only while the TV is awake.
- If pairing is refused or the TV stops accepting keys, clear that system app's data:
  Settings > Apps > See all apps > Show system apps > Android TV Remote Service > Storage > Clear data.
  You then have to pair once more, because the TV forgets the phone's certificate.
- Do not look for a "remote control" setting to switch on. There is none; the service runs by default.
- Some TVs show a "use your phone's keyboard" prompt. This version does request the keyboard
  channel, so you may see that prompt on the TV when you open Type to the TV. Accept it; the text then
  goes into the TV's field.

## What is verified and what is not
Verified here:
- The protocol layer and the UI logic: 88 automated tests, including full TLS handshakes against a mock
  TV on loopback (pairing with a real six-character code path, a wrong code rejected before sending, a
  bad secret rejected by the server, and a remote session with keys, ping/pong and volume), the
  text-channel messages and the TV's "field is open" reply, and the wake-on-LAN packet and address
  checks.
- The APK builds, is signed, and installs as a normal Android package.

Not verified, because there is no Android TV and no physical phone in the build environment:
- The app running on a real phone, and its layout on a real screen.
- Pairing with a real TCL Google TV set, and every button on real hardware.
- Typing on the TV and wake-on-LAN: both are built to the protocol and to the documented packet
  layout, but neither has run against a real TV. Wake-on-LAN also depends on the TV's own wake
  setting and on the router passing broadcasts.
- Discovery on a real network with a real router (multicast is often filtered; the manual IP field is
  the fallback).

If something fails on the real set, the app's own messages say which step failed: not reachable, not an
Android TV, or pairing rejected.

## Signing
`tvremote-release.apk` is signed with the project key in `keystore/release.keystore`
(password in `keystore/release-password.txt`). Keep both: an update must be signed with the same key or
Android refuses to install it over the old one.
