# Android TV remote protocol: grounded notes

Sources used (read, not recalled):
- tronikos/androidtvremote2 (the client Home Assistant uses): remotemessage.proto, polo.proto,
  pairing.py, remote.py, base.py, androidtv_remote.py, certificate_generator.py
- libremote-android-tv PROTOCOL.md (static analysis of the Android TV Remote Service APK + live tests
  against an Android TV 14 emulator)
- Ayaan48/universal-tv-remote README, iobroker.androidtv docs (ports, mDNS, certificate behaviour)

## Transport
- Two TLS servers on the TV: 6467 pairing, 6466 remote. Both require a client certificate.
- The TV presents a self-signed RSA certificate. Its subject carries the device name in CN and the
  Wi-Fi MAC in dnQualifier (2.5.4.46). That is how a phone names a TV before pairing.
- Every message is a protobuf message preceded by its length as a varint.
- TLS 1.0/1.1 and all _CBC_ suites are disabled by the service.
- The pairing port accepts any client certificate. The remote port accepts only certificates the TV
  stored during a successful pairing, so an unpaired phone fails the handshake (under TLS 1.3 that
  can surface on the first read, not at handshake time).

## Pairing (port 6467, "Polo")
Sequence: PairingRequest(service_name="atvremote", client_name) -> PairingRequestAck ->
Options(encoding HEXADECIMAL, 6, role INPUT) -> Options echo -> Configuration(HEXADECIMAL, 6,
client_role INPUT) -> ConfigurationAck -> (TV shows 6 hex chars) -> Secret -> SecretAck.

The code is `hex(hash[0]) || nonce`. hash = SHA-256(client_modulus || client_exponent ||
server_modulus || server_exponent || nonce), unsigned big-endian, phone first. The first byte is a
checksum the phone can verify before sending anything.

TV-side consequences that matter to the app:
- On success the TV stores the phone certificate and deletes any stored certificate with the same
  subject DN, so every install needs a unique certificate subject.
- Failed attempts are rate limited (30 s after the 5th failure, escalating).

## Remote (port 6466)
The TV speaks first: RemoteConfigure(code1 = feature bitmask, device_info{vendor, model,
app_version}). The client answers with its own RemoteConfigure and RemoteSetActive; the TV then
sends RemoteStart(started=true). Keys are fire-and-forget RemoteKeyInject(key_code, direction).
The TV pings every few seconds and expects RemotePingResponse; it also pushes
RemoteSetVolumeLevel(level, max, muted).

Feature bits: PING 1, KEY 2, IME 4, VOICE 8, UNKNOWN_1 16, POWER 32, VOLUME 64, APP_LINK 512.
This app asks for PING|KEY|POWER|VOLUME|APP_LINK = 611 (no IME, no voice).

## What the protocol cannot do
- No pointer/mouse injection. There is no touch, pointer or cursor message in remotemessage.proto.
  A "mouse" or "screen pad" mode can only move the TV's focus with D-pad key steps; there is no free
  cursor and no real left/right click. Left click = DPAD_CENTER; there is no right-click equivalent
  (nearest is KEYCODE_MENU).
- No playback state. The protocol reports power, current app and volume only, so "switch to media
  controls when a video plays" cannot be driven from the phone alone. The TV-side alternatives are
  ADB (`dumpsys media_session`) or a companion app on the TV.
- No channel list or channel names: channel up/down are plain KEYCODE_CHANNEL_UP/DOWN keys.

## Keys used
Power 26, home 3, back 4, menu 82, dpad 19/20/21/22, center 23, volume 24/25, mute 164,
channel 166/167, media prev 88, rewind 89, play/pause 85,
fast forward 90, next 87, guide 172, search 84, voice assist 231.
