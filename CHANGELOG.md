# Changelog

This repository starts at 1.2.0. Earlier builds (1.0.0 to 1.1.12) were shipped as signed APKs while
the project was developed without version control, so they have no tags, commits or diffs here. Their
notes are reconstructed from the build reports sent with each one, in [HISTORY.md](HISTORY.md).

## 1.2.15 - versionCode 39

Three changes to typing: the edit replaces the field instead of appending to it, the sheet opens when
the TV asks for text, and the TV's own text shows up in the box.

- **A text edit is a replacement, not an insert.** The edit now names the range it replaces: start 0,
  end the length the TV last reported, value the whole new text. Sending the value at the end of the
  field made the set append the entire value on every keystroke, which is how a field ended up
  reading "ii100101100 daysii100101100 days". An empty box sends a replacement with an empty value,
  which clears the field.
- **The sheet opens when the TV asks for text.** Field 22 with a focused field is the set asking for
  input, and it now opens the sheet, after a key press in that session and while the app is in
  front. A field announcement that arrives before any key press is still only a snapshot, so
  reconnecting and resuming still open nothing, and a field he closed stays closed.
- **The TV's own text is in the box.** When the sheet opens it is filled from the TV's current value
  (field 22, or field 20 if 22 has not arrived), and it keeps following the TV while he has not typed
  anything. Once he types, his text wins until the TV reports a change he did not cause. Nothing
  adopted from the TV is ever sent back.

## 1.2.14 - versionCode 38

One change: the typing sheet no longer opens itself when it has nothing to open for.

- **The first field announcement of a session is a snapshot, not a request.** When a session comes up
  the TV re-announces whatever field it already has. 1.2.13 treated that as a fresh focus and opened
  the sheet on its own when the app was reopened. It is now recorded as the known field and nothing
  opens.
- **Only a real change opens it**: a different field, a field after the TV reported the previous one
  gone, and only while the app is in front. Resuming the app and reconnecting never open it, and a
  field he closed stays closed.
- The sheet still shows the TV's text whenever it is open, snapshot or not.

## 1.2.13 - versionCode 37

Two changes: the typing sheet opens by itself when the TV has a text field, and it shows the text
already in that field.

- **The sheet opens when the TV asks for text.** When a field on the TV gains focus the app now opens
  the typing sheet on its own, instead of waiting for the keyboard button. It stays shut unless the
  app is in front and focused, so it cannot pop over a dialog or from the background, and once it has
  been closed for a field it does not come back for that field. A different field, or the same one
  after it closed, may open it again.
- **The TV's own text is in the box.** The field's current value and its label are shown when the
  sheet opens, and the box follows what the TV reports. While the phone's box has focus the phone's
  text wins, because the TV's echo is behind the typing; when the box is not focused the TV's version
  is adopted.

## 1.2.12 - versionCode 36

One change: typing to the TV now carries the counters the TV asked for, which is why text was
disappearing into a set that never complained.

- **Text edits echo the TV's own IME counters.** The set sends its live `ime_counter` and
  `field_counter` in field 20 when a text field comes up. The parser had no case for that message, so
  every edit we sent carried `field_counter` 0 and a counter we made up ourselves, and the TV threw
  each one away without an error. That is exactly what "type and nothing appears" looks like.
- **Field 21's counters are now a fallback only.** They arrive as a stale placeholder on real
  hardware, so they are used only when the TV has never sent field 20.
- **Typing goes out as batch edits (field 21)**, the channel the protocol defines for text, instead
  of a phone-sent field 20, which no capture shows a TV accepting.
- **The protocol log now says what happened**: each text edit logs the `ime_counter` and
  `field_counter` it used, and each field-21 echo from the TV logs whether the field counter moved
  forward. An advanced counter means the TV took the edit; unchanged means it did not.
- Unhandled TV messages now log their byte length too (field 24 still shows up and is still
  unidentified in the public protocol).

## 1.2.11 - versionCode 35

Five changes: the microphone is gone, and four connection fixes.

- **The microphone is removed.** The mic button in the text sheet, the mic key in the bottom grid,
  the voice switch and voice-language row in settings, the speech request and its result handling,
  the stored preference behind them and the mic icon are all gone. Voice input was the thing that
  made the app re-enter its own result handling and crash (issue #1); it is removed rather than
  patched.
- **The TV's certificate is pinned (issue #5).** The remote port no longer trusts any certificate.
  The phone stores the TV's SHA-256 fingerprint and compares it on every connection. A TV paired
  before this build has no stored fingerprint, so the first certificate it presents is accepted once
  and remembered: the existing pairing keeps working, and only a mismatch after that is refused,
  with a plain sentence and the offer to pair again. The cipher list is now an allowlist, and the
  plain socket is closed when TLS setup fails.
- **The power key is never sent to a TV that is already on (issue #2).** The app acts only on the TV
  itself reporting `started=false`, never on a connecting or unknown state. A press with no ready
  session still sends the wake packet and the key, exactly as 1.2.10 does.
- **A replaced session can no longer disconnect the live one (issue #3).** Callbacks carry the
  session that produced them, and a late callback from an old session is ignored.
- **The read loop is a loop again (issue #4).** No recursion per message, one disconnect report per
  session, a timeout in the middle of a message is reported as such instead of being misread, and a
  write to a dead socket now ends the session instead of leaving it looking connected.

## 1.2.10 - versionCode 34

One change: a press always wakes the TV, even while the app's own connect is running.

- **The wake packet goes out first, unconditionally.** In 1.2.9 the one-attempt guard was also taken
  by the app's own launch connect, so a press during that window was refused and nothing was sent:
  no packet, no key. The guard now belongs to presses only, and a press takes it whether or not an
  attempt is already in flight.
- **The power-key flag is set immediately, and if the set has already reported `started=false` the key
  goes out at once** on the socket that is open, instead of waiting for a message the TV has already
  sent. Still one key per session.
- **Kept from 1.2.9:** the wake sequence stops the moment the state is READY, and the power button and
  the device-list wake stay disabled while a wake the person started is running. A second press during
  that wake still sends nothing.
- Everything else is 1.2.9, unchanged.

## 1.2.9 - versionCode 33

One change: the wake sequence stops the moment the TV is READY.

- **When `started=true` arrives, the sequence is over.** No further wake packets, no request for a
  connection, and the session that just came up is left alone. 1.2.8 kept asking on a fixed cadence
  and, four seconds after the set had come up, closed the session that was working and sent the
  whole packet set again.
- **`requestConnect` now returns early when the session is READY**, so no caller anywhere can tear
  down a live session by asking for another one.
- **The sequence watches the state every 250 ms instead of sleeping 1.5 s at a time**, so it notices
  READY within a quarter second rather than up to a second and a half later. The window is still
  eighteen seconds and the packets sent are unchanged.
- **The power button is disabled while a wake attempt is running**, and dimmed so it is visibly off.
  It comes back when the TV is READY, or when the attempt ends with its plain sentence. A second
  press during a wake sends nothing at all.
- Everything else is 1.2.8, unchanged: the packet targets, the boot hold, the one POWER key, the
  plain sentences. No typing work, no reachability probe, no new screens.

## 1.2.8 - versionCode 32

One change: one POWER key on the wake path, before the TV reports started=true.

- **After the wake packet, once the session has completed the configure and set-active exchange,
  the app sends one KEYCODE_POWER frame.** A set whose network stack woke but whose panel stayed in
  standby gets the same request the physical remote sends. It is sent while the TV still reports
  `started=false`, on the socket that is already open.
- **Once per wake attempt.** The flag is set only by the power button and consumed by the session,
  so a reconnect the app started by itself never presses a key on a TV nobody asked to wake.
- **If `started=true` follows, the session goes READY as in 1.2.6.** If the TV closes the connection
  instead, the existing behaviour and its plain sentence are unchanged; there is no new retry logic.
- **Two log lines:** one when the key is sent, one when `started=true` follows it, so the diagnostics
  show whether the set acted on it.
- Everything else is 1.2.7, unchanged: the wake packet targets, the boot hold, the plain sentences,
  the power button. No typing work, no reachability probe, no new screens.

## 1.2.7 - versionCode 31

One change: the wake packet is also sent to the TV's own address.

- **The two broadcasts are sent exactly as before.** 255.255.255.255 and the subnet broadcast, on
  UDP 9 and 7, twice, 250 ms apart. Nothing about them changed.
- **The same packet is now also sent as a unicast datagram to the TV's stored address**, on the same
  two ports, in the same two rounds. Some sets ignore a broadcast and only wake from a packet
  addressed to them.
- **One log line per send**, naming the target and port, so the diagnostics show which of them went
  out and which one the set answered.
- Everything else is 1.2.6, unchanged: the boot hold, the plain sentences, the power button. No key
  press before `started=true`, no typing work, no reachability probe, no new screens.

## 1.2.6 - versionCode 30

One change: the session is held while the TV says it is starting up.

- **A set that reports `started=false` is booting, not refusing the phone.** The handshake now keeps
  that session open, keeps answering the set's pings, and looks again every quarter second for up to
  two minutes. No socket is closed and no new TLS connection is opened while it waits.
- **The wait ends the moment the TV reports `started=true`.** The session goes to READY as usual.
- **The ten-second handshake timeout is unchanged for every other case.** A TV that answers nothing,
  or never says `started=false`, still fails after ten seconds exactly as in 1.2.5. The patient wait
  only starts after the set itself says it is booting.
- **If two minutes pass without `started=true`,** the wait ends once with one plain sentence and the
  normal retry takes over.
- **No raw exception text reaches the status line.** Socket closed, timeouts, end of stream, TLS and
  unknown-host failures each map to one plain sentence; the exception's own message stays in the log.
- While the app is waking the TV, the status line says "Waking the TV..." and nothing else; a failed
  attempt in between is not reported.
- Everything else is 1.2.5, unchanged: no typing work, no reachability probe, no new screens.

## 1.2.5 - versionCode 29

One change: the power button.

- **With a live session it sends the POWER key, exactly as 1.2.3 does.** Nothing about that path
  changed.
- **Without a live session it no longer asks for a key press that has nowhere to go.** It sends the
  Wake on LAN magic packet with the stored MAC and the status line says "Waking the TV...". This is
  the case that did nothing before: a cold start, or a TV in standby.
- If no TV is paired it says so. If Wake on LAN is switched off in Settings it says that, instead of
  pretending to try. When no MAC was ever learned, the existing "No MAC address" dialog explains
  where one comes from; no new screen was added.
- Everything else in this build is 1.2.3, unchanged. 1.2.4 was withdrawn: it regressed the app on his
  TV and is superseded by 1.2.3 and this.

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
