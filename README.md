# TV Remote

A phone remote for Android TV and Google TV sets, built as a plain Android app with no third-party
libraries. Black and yellow, one screen.

- D-pad with OK, media row, volume with the TV's real level, channel and mute keys.
- Type on the TV: the phone's keyboard sends text into the text field that is open on the TV.
- Dictation through the phone's speech recognition, sent to the same field.
- Wake on LAN from the power button when the TV is in standby.
- Settings: dark or light theme, any accent colour, six fonts, button count and size, which parts of
  the screen to show.

It talks to the TV over the Google TV remote protocol (TV port 6466) and pairs with the six-character
code the TV shows. The protocol is served by the TV's own **Android TV Remote Service**, so nothing
has to be installed on the set.

## Build

Requires a JDK 17 and an Android SDK with `android.jar` (API 33 or newer) and build-tools providing
`aapt2`, `d8`, `apksigner` and `zipalign`.

```sh
./build-apk.sh     # aapt2 link, javac, d8, zipalign, apksigner -> build/apk/
./run-tests.sh     # JVM test suite: protocol, TLS handshakes against a mock TV, UI logic
```

`build-apk.sh` signs with `keystore/release.keystore`. That key is not in this repository; an update
must be signed with the same key as the installed app or Android refuses to install it over the old
one.

## What is verified and what is not

Verified by the test suite: the message encoding, the TLS pairing handshake and the remote session
against a mock TV on loopback, the text channel's messages, the wake-on-LAN packet and address
checks, and the layout arithmetic. The APK builds, is signed (v1+v2+v3) and installs as a normal
package.

Not verified, because there is no Android TV and no physical phone here: the app running on a real
phone, pairing with a real set, and every button on real hardware. Typing on the TV and wake-on-LAN
follow the protocol and the documented packet layout but have not run against a TV.

See `INSTALL.md` for the user-facing install and pairing guide.
