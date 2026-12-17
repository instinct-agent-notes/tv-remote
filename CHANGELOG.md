# Changelog

This repository starts at 1.2.0. Earlier builds (1.0.0 to 1.1.12) were shipped as signed APKs while
the project was developed without version control, so they have no tags, commits or diffs here. Their
notes are reconstructed from the build reports sent with each one, in [HISTORY.md](HISTORY.md).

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
