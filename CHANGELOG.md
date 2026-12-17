# Changelog

This repository starts at 1.2.0. Earlier builds (1.0.0 to 1.1.12) were shipped as signed APKs while
the project was developed without version control, so they have no tags, commits or diffs here. Their
notes are reconstructed from the build reports sent with each one, in [HISTORY.md](HISTORY.md).

## 1.2.4 - versionCode 28

The power button turns the TV on from a cold start, and a booting TV is waited for instead of dropped.

- **The power button works without a session.** It now decides on the session, not on the error
  state: a live session sends the POWER key; anything else (no session, still connecting, failed)
  sends the wake packet with the stored MAC and shows "Waking the TV...". The same rule applies when
  a TV is picked from the list, so a set in standby is woken instead of only reported unreachable.
- **A booting TV is no longer a failure.** When the set answers and reports `started=false`, the app
  keeps that socket, nudges it every two seconds and waits up to sixty seconds for `started=true`,
  instead of closing and reopening the connection every one to three seconds. Only after that window
  does it report that the TV did not finish starting.
- **A wake packet is sent with the truth about the network.** Before sending, the app checks whether
  the TV is on the network at all (neighbour table, then one short TCP attempt) and reports either
  "on the network but its remote service is not answering" or "not on the network at all - it has
  dropped off Wi-Fi in standby, so no app on this phone can wake it". The answer is kept and shown in
  the wake test screen.
- **The version sent to the TV is the real one.** RemoteConfigure used to report a hardcoded 1.2.0;
  it now reports the installed package version, so logs and the TV agree.
- **Typing follows the TV's IME counters.** The set sends its `ime_counter` and `field_counter` in
  field 20; the app now parses them, echoes them back in every injection and increments the counter,
  and refuses an older edit rather than moving the counters backwards. A mismatched counter is why
  typed text never appeared. The typing sheet also opens by itself when the TV announces a field, and
  the commit button flushes what is owed and sends Enter.
- Not in this build: the in-app What's new and How it works screens, and the review findings.

## 1.2.3 - versionCode 27

Typing that reaches the TV, a faster touch page, held keys that repeat, and one reconnect supervisor.

- **Typing goes out as you type.** Each character is injected into the TV's text field (field 20,
  RemoteImeKeyInject) the moment it is typed, with a queue that merges only what arrives faster than
  the wire can take. The commit button flushes what is owed and then sends Enter so the TV accepts it.
  The TV's field 20/22 replies are parsed, so the sheet knows whether a field is open and says "open a
  text field on the TV first" instead of dropping keystrokes.
- **Touch page speed.** The old touch page threw away movement between steps, so slow drags did
  nothing. The remainder is kept, one frame can emit several steps, and Settings has a 0.5x to 10x
  slider (default 3x) showing the value in use.
- **Held keys repeat.** A press sends one key at once; after 400 ms it repeats at 150, 150, 100, 100,
  then 70 ms gaps, and stops the instant the finger lifts or the touch is cancelled.
- **One reconnect supervisor.** A second connect request while a loop is running is now a no-op, so
  the app can no longer run several loops that each restart the backoff at attempt one. A power-off
  stop blocks automatic reconnects until the user asks again.
- **Wake test.** Settings > Power on now shows the MAC and where it came from, where the packet goes,
  and the time of the last attempt, plus what the app cannot control.
- Not yet in this build: the in-app changelog and "how it works" screens, and the subnet ARP scan.

## 1.2.2 - versionCode 26

The crash on the pairing screen, and a TV that stops answering.

- **Fixed: the app closed itself while the TV showed its pairing code.** Closing the pairing socket on
  the UI thread threw `NetworkOnMainThreadException` from the TLS shutdown, which killed the process.
  Every socket close now runs on a background thread and is safe to call twice: pairing, the remote
  connection and the address probe.
- **Fixed: the pairing session no longer belongs to the screen.** The probe/pair/code flow lives in the
  application object, so a re-created screen (rotation, keyboard, theme) finds the same open session
  and the code entry it was in. The pairing screen also handles the configuration changes itself.
- **A silent probe is no longer a failure.** `NO_SERVICE` from an address this phone has paired with is
  retried with backoff and pairing is still attempted, because the pairing port is the authority. A
  wrong address gets a different message. Leaving the screen detaches it; it never closes the session
  and never waits on a socket.
- **Fixed: a device name was stored as the TV's MAC address.** The certificate's dnQualifier holds
  `G10_4K_GB/G10/Smart TV Pro` on a TCL set, and that text went into the MAC field. The MAC field now
  only accepts a real MAC; a paired TV is remembered by the SHA-256 fingerprint of its certificate
  plus its last address, with the advertised name used only as the label. Entries saved by earlier
  builds keep their address, move the stray text to the display name, and say in Settings and in the
  TV list that they need one more pairing to be identified.
- **The TV is followed when its address changes.** Discovery at launch (and once after a failed
  connection) probes what it finds, matches it by the MAC in its certificate (name as fallback),
  rewrites the stored address and reconnects.
- **Connecting retries with backoff** (1.2 s, 2.5 s, 4 s) before saying the TV is unreachable, and says
  it may be asleep rather than that it is gone.
- **A rejected code asks the TV for a new one** and keeps the code screen up.
- **Fixed: the status line was clipped.** It was one centred line, so a message wider than the screen
  lost its first characters. It now wraps to two lines inside the screen padding.
- **Fixed: the volume pill ran past the bottom edge.** The whole column is budgeted in one place
  (`LayoutSpec.ringSizeDp`): the bottom row is capped at a share of the screen, the pills and grid
  buttons shrink with it, and the screen scrolls rather than cutting a control off. Checked at
  360x640, 360x720, 411x731, 411x892 and 480x800.
- **Wake on LAN uses a real MAC.** A description is no longer accepted as one; the MAC is read from
  the phone's neighbour table after the TV answers (or typed in Settings), and the packet goes to
  ports 9 and 7. The messages now separate "wake packet sent, waiting", "no valid MAC to send to" and
  "sent, but the TV did not answer".
- **No more retry storm against a TV that is off.** The reconnect backoff is one second doubling to a
  thirty-second cap, seven attempts in about a minute; retries stop while the app is in the background
  and the moment the TV goes off after a power press, which now offers the wake path instead.
- **One session at a time.** A second connect closes the first session before opening a new one.
- **Field 20 is no longer logged as unhandled**: it is the input-method message the TV echoes back.
- 123 tests pass, including the pairing flow driven through probe OK, pairing started, then a silent
  probe with the session still open, and a set that advertises a name and no usable MAC. Not verified
  on real hardware: no phone or TV here.

## 1.2.1 - versionCode 25

New app identity, same features.

- The application id and every package path changed to `com.sherook.tvremote`. The build is signed
  with a new key (CN=Sherook TV Remote). This is why 1.2.1 cannot install over 1.2.0: uninstall the
  old app, install this one, pair the TV again.
- Nothing else changed. Every feature from 1.2.0 is here, and the test suite is unchanged at 88
  passing tests.
- The keystore is not in this repository. It lives in `keystore/` beside the build script, with its
  password in `keystore/release-password.txt`; both are ignored by git and a copy of the password is
  held in the user's vault.

## 1.2.0 - versionCode 24

Typing and voice, and turning the TV on from the phone.

- **Type to the TV.** The keyboard key opens a sheet with one text box that writes into the text field
  that is open on the TV. Every change is sent as the whole field, 150 ms after typing stops, so
  deleting works as well as adding. The sheet shows whether the TV has a text field open; when it
  does not, nothing is sent and what you typed is kept and pushed as soon as a field appears.
- **Dictation.** The microphone dictates with the phone's speech recognition and puts the words in the
  same box. They are sent automatically or left for you to send, per the new setting.
- **The text channel is negotiated.** The client now asks the TV for its input-method bit, which is
  what makes the TV route the phone's text into its focused field and tell the app when a field opens
  or closes.
- **Wake on LAN.** The power button sends a magic packet when the remote is not connected and the
  TV's MAC address is known, then keeps trying to connect for about 18 seconds before saying the TV
  did not wake. The MAC is captured during pairing, and can be typed in under Settings > Power on.
  When the MAC is missing, or the phone and the TV are on different networks, the app says so instead
  of sending a packet that cannot work.
- **Settings: Keyboard and voice.** Type on the TV, open the keyboard automatically, voice sends
  automatically, and the voice language (the phone's, since dictation is the phone's speech
  recognition).
- **Settings: Power on.** Wake on LAN, the TV's MAC address with an edit dialog, and wake when the
  app opens (off by default; an explicit power press still wakes the TV).
- Tests: 88, up from 74. New coverage for the two text-channel messages and the TV's field-open
  reply, the wake-on-LAN packet, MAC parsing and formatting, and the broadcast and subnet arithmetic.
