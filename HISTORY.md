# Version history, 1.0.0 to 1.1.12

Reconstructed. These builds were shipped as signed APKs while the project had no version control, so
there are no commits, tags or diffs for them. Each entry below is written from the build report that
went out with that version at the time, not from a repository. No dates or hashes are claimed for
these versions. The real, committed history of this repository starts at 1.2.0.

## 1.0.0

The first working build. One screen to the approved layout: power on the left, the TV's name with a
connection dot in the middle, settings on the right; a media row; a D-pad ring with OK; a touch page;
a channel pill; a grid of home, menu, keyboard, back, microphone and mute; a volume pill showing the
TV's own level. Discovery over mDNS with a manual IP fallback and a probe that rejects anything that
is not an Android TV, pairing with the six-character code (the checksum is checked on the phone
before anything is sent), the connection on a background thread, key injection for every working
button, and plain-English errors. The keyboard and microphone buttons opened an honest explanation
instead of pretending. minSdk 23, targetSdk 33, 31 protocol tests.

## 1.0.1

Rebuilt after Play Protect blocked the install: targetSdk 35 (Android 15), minSdk still 23.

## 1.0.2

Crash fixed after pairing: the code that ran the moment pairing succeeded set a status line that had
been declared but never created. Added a crash reporter (full stack trace plus a timestamp) and a
ring buffer of the last 120 state transitions, included in the report, and null-checked the
post-pairing path.

## 1.0.3

Pairing became its own screen, "Choose your TV": each set found on the network is a card with an
icon and its address, a refresh control re-runs discovery, the manual IP option was demoted to a
fallback, and the code entry became six boxes that jump focus as you type. Error states made
specific: wrong code, discovery unavailable, nothing found.

## 1.0.4

Every icon enlarged to fill about 62 percent of its button's smaller dimension, up from 44 percent,
with thicker strokes. Layout, colours and sizes unchanged.

## 1.0.5

The "Connected but not connected" contradiction fixed at the root: state is single-sourced, and
connected means the TV's RemoteStart has arrived. The handshake was corrected to the service's real
order (receive Configure, answer Configure, wait for the TV's SetActive, answer SetActive). Added a
Diagnostics screen with the last 200 protocol events, and moved toasts under the media row so they
never cover a button.

## 1.0.6

A false "not connected" removed: the send path required the ready flag and reported anything else as
a failure. Identified field 50 as RemoteSetVolumeLevel and its field numbers, confirmed the feature
mask reading (639 on the test set), and added a "Test keys" button to diagnostics.

## 1.0.7

The client now asks for everything the TV offers except the IME bridge (635 on the test set), logs
every feature bit by name, and sends real device information in its Configure.

## 1.0.8

The build that made the remote work on real hardware. Every key press had been written to the socket
on the UI thread; Android threw NetworkOnMainThreadException, the send path swallowed it and logged
"sent", so keys never reached the TV and the service eventually dropped the connection. All writes
moved to one background thread, state single-sourced through one connection object, and a test added
that asserts the reported status and the send result agree. 37 tests.

## 1.0.9

Built (versionCode 10), but no separate build report was sent, so this reconstruction has no note for
it beyond that.

## 1.1.0

The visual pass. Button fill #1E1E1E on the #0A0A0A background with a 1.5dp border and a brightening
pressed state; D-pad ring 340dp with an accent border and a 134dp OK; the bottom cluster re-measured
with taller pills and round grid buttons; the volume pill fills from the bottom with the accent; four
themes (yellow, blue, green, light); six bundled fonts with no system fallback; buttons per row 3 to
6; independent toggles for the media row, page dots, channel pill and volume pill. 45 tests.

## 1.1.1

Crash fixed: CalledFromWrongThreadException. The reader thread that parses messages from the TV was
calling listeners directly, so view code ran on a socket thread. Every listener callback now goes
through one dispatcher that posts to the main thread, and a test asserts the thread.

## 1.1.2

Buttons and background separated (fills #262626 on #0A0A0A, border #3A3A3A, pressed #323232), and the
light theme stopped hiding the accent: a very light accent is darkened just enough to stay visible, so
the hue is kept. Shipped with a swatch render of the four palettes.

## 1.1.3

Side padding fixed, the back arrow made to leave Settings, the media-row path that could throw
(recreate and reconnect) removed, and a launcher icon added.

## 1.1.4

The D-pad arrows stopped carrying their own fills and sit on the disc instead. Settings fixes, and
the first renders of both screens, delivered before installing.

## 1.1.5

The app always opens on the remote instead of the pairing screen; the TV's name became a control that
opens the list of paired TVs; reconnecting and the colour dot reworked; an offline banner added; the
pairing screen's no-TV state fixed.

## 1.1.6

A render-script bug (missing media glyphs and bottom row in the picture, not in the app) corrected,
and a duplicate link removed.

## 1.1.7

Off-white text instead of pure white, theme and accent split into two separate controls, bigger D-pad
arrows, and a button size control.

## 1.1.8

The real cause of the pills touching the screen edges: every screen called setFitsSystemWindows(true)
on its root while also setting its own padding, and that call replaces padding with the system insets.
Replaced with an inset listener that adds to the padding instead.

## 1.1.9

The Accent row was in the code but was never added to the screen - a mistake in an earlier edit, not a
layout problem. Fixed, and the call site was read back rather than assumed.

## 1.1.10

The custom accent chip became a neutral circle carrying a white plus instead of the droplet.

## 1.1.11

Nine items in one build: the D-pad disc no longer clips at the edges, arrow sizing, whites, a proper
gear icon, pill sizing, the six grid buttons, "Accent" no longer truncating, three accents plus a
real colour picker, and one padding value used everywhere.

## 1.1.12

Six items: the D-pad's touch target became the whole quadrant while the icon is drawn separately, pill
icons, the gear, a settings inset that had been applied twice (48dp instead of 24dp), IBM Plex Sans
Arabic glyph coverage, and the remaining glyph set.
