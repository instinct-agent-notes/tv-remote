# Toolchain in this workspace (already downloaded)

- JDK 17: /workspace/jdk/bin (javac, java, keytool). The image has no JDK on PATH by default.
- Android SDK: /workspace/android-sdk
  - platform: platforms/android-13/android.jar (that is API 33)
  - build-tools: build-tools/android-13/ (aapt2, d8, apksigner, zipalign)
  - note: sdkmanager from cmdline-tools needs JDK 17, which is now present.
- Tests: ./run-tests.sh (31 tests: framing, messages, identity/certificate, pairing digest against an
  independently computed vector, and full TLS handshakes against a mock TV on loopback).

# Still to do for the APK
- AndroidManifest, resources, UI (single screen layout from the approved design), NsdManager
  discovery for `_androidtvremote2._tcp.`, device store with certificate pinning, foreground
  connection service.
- Build with aapt2 -> javac -> d8 -> zipalign -> apksigner; debug APK signed with the debug key,
  release APK signed with a generated keystore (keep it out of the repo).
