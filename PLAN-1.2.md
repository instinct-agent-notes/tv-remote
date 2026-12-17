# Plan for 1.2: type and talk to the TV, and wake it from the phone

No code written yet. This is what it takes, what the UI looks like, and what can fail.

## 1. Type and talk to the TV

### What the protocol gives us
His TV advertised features 639 in the 1.1.2 log: PING, KEY, IME, VOICE, UNKNOWN_1, POWER, VOLUME,
APP_LINK. We currently ask for everything except IME (we ask 611) because the bridge was never
implemented. So the set already supports this; nothing new is needed from the TV side.

The remote protocol carries a text-field channel: the phone registers as the TV's input method, the
TV tells it when a text field gains focus, and the phone sends the field's text. The messages are in
the proto already vendored in the project (RemoteImeKeyInject, RemoteImeBatchEdit,
RemoteImeShowRequest). Their exact field numbers and semantics have to be read from that proto and
tested before any code goes in, the same way the key path was.

Voice, two ways:
- The protocol has its own voice stream (FEATURE_VOICE, RemoteVoiceBegin / Payload / End) where the
  TV does the recognition. That needs audio encoded the way the service expects, which cannot be
  verified without the TV. A wrong guess ships a broken microphone.
- The phone's own speech recogniser turns speech into text, and the text goes over the same channel
  as typing. This is what the brief asks for and it is the honest path.

### How text reaches the TV
1. On connect, if the TV offers IME, we ask for it and register the phone as an input method.
2. When a text field gains focus on the TV, it sends a show request. The app marks the field ready
   and, if the setting is on, opens the sheet with the phone keyboard.
3. Typing sends the whole field as a batch edit, debounced by about 150 ms, so the TV's field
   mirrors the phone's.
4. Send closes the sheet. Back just hides it; the field stays in sync.

### When no text field is focused
- The sheet opens in a waiting state: "Open a search box or a text field on the TV", Send disabled.
  We keep listening for 30 seconds and enable it the moment a field appears. If he has already typed,
  the text is pushed then.
- If the TV does not offer IME at all, the keyboard key explains that instead of opening the sheet.

### Voice
- Mic in the sheet uses the phone's speech recogniser. The audio never goes through our socket; it is
  the phone's recogniser that may use the network, and only if that language has no offline model.
- The words land in the field so he can correct them before sending. "Voice sends automatically"
  sends the result immediately instead.
- Language follows the phone by default.

### Settings: Keyboard and voice
- Type on the TV (on)
- Open the keyboard automatically (on)
- Voice sends automatically (off)
- Voice language (Phone language)

### What can go wrong
- The IME message semantics are unverified against a real TV until we try them.
- Apps can mark fields as password or disabled; the TV will not take text there.
- Some apps show their own on-screen keyboard alongside the phone's.

## 2. Wake on LAN

### Getting the MAC
The TV's certificate carries its Wi-Fi MAC in the dnQualifier attribute (2.5.4.46). The app already
parses it (ServerCertInfo.macAddress) and uses the CN as the TV name. So at pairing we can store the
MAC with the device and never ask him for it.
- Caveat: that is the Wi-Fi MAC. If the TV is wired, the Ethernet MAC is a different address and this
  one may not wake it. Some sets also ship an empty or placeholder value.
- So the MAC is editable: a "TV MAC address" row in Settings, with a hint where to find it (TV:
  Settings > System > About > Status, or the router's client list).

### Sending the packet
- Magic packet: six 0xFF bytes, then the MAC sixteen times, UDP port 9.
- Sent twice, 250 ms apart, to 255.255.255.255 and to the subnet broadcast address worked out from
  the phone's own IP and netmask.
- Then poll the remote port every 500 ms for up to 20 seconds and connect the moment the TV answers.

### When it fires
- Power button while the app knows the TV is unreachable: send the packet instead of a key press. The
  button shows a progress ring and the status line says "Waking the TV...".
- On launch, optional and off by default: if the last TV has not answered within three seconds and a
  MAC is known, send one packet.

### What can fail, plainly
- The TV's own wake setting must be on (TCL: Settings > Network > Wake on LAN or networked standby).
  Without it the packet is ignored and nothing on the phone can fix that.
- The TV must be in standby, not switched off at the wall.
- Wi-Fi wake is unreliable on many sets; Ethernet is dependable.
- Broadcast can be blocked: guest Wi-Fi, AP isolation, some mesh systems. A phone on mobile data, a
  VPN or another network cannot reach it at all. The app can detect "not on the same subnet" and say
  so rather than pretending to try.
- A wrong MAC (Wi-Fi versus Ethernet) does nothing at all. The settings row shows which MAC we hold.

### Settings: Power on
- Wake on LAN (on)
- TV MAC address (from pairing, editable)
- Wake when the app opens (off)

## Order of work
1. Text channel: proto read, session work, sheet UI, tests against a fake IME session.
2. Voice on top of it: recogniser plus the same send path.
3. Wake on LAN: MAC from pairing, packet builder with a byte-level test, wake state on the power
   button, subnet check with a test.
4. Settings rows last, so they describe what actually works.

Each step ends with tests that can run without a TV, and a build only when the previous one is green.
