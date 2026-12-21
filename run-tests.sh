#!/bin/sh
# Compiles the protocol library and runs the JVM test suite.
set -e
cd "$(dirname "$0")"
export PATH=/workspace/jdk/bin:$PATH
rm -rf build/classes build/test-classes
mkdir -p build/classes build/test-classes
javac -d build/classes $(find src/main/java/com/sherook/tvremote/proto src/main/java/com/sherook/tvremote/net -name '*.java') \
  src/main/java/com/sherook/tvremote/app/TvConnection.java src/main/java/com/sherook/tvremote/app/ProtocolLog.java \
  src/main/java/com/sherook/tvremote/ui/Theme.java src/main/java/com/sherook/tvremote/app/SettingsSnapshot.java \
  src/main/java/com/sherook/tvremote/app/LayoutSpec.java src/main/java/com/sherook/tvremote/app/ScanWindow.java src/main/java/com/sherook/tvremote/app/StatusColor.java src/main/java/com/sherook/tvremote/app/TextFit.java src/main/java/com/sherook/tvremote/app/DpadGeometry.java src/main/java/com/sherook/tvremote/app/WakeOnLan.java src/main/java/com/sherook/tvremote/app/WakeRetry.java src/main/java/com/sherook/tvremote/app/WakeGuard.java \
  src/main/java/com/sherook/tvremote/app/DeviceMatch.java src/main/java/com/sherook/tvremote/app/PairingFlow.java \
  src/main/java/com/sherook/tvremote/app/TypeQueue.java src/main/java/com/sherook/tvremote/app/PointerSpeed.java src/main/java/com/sherook/tvremote/app/KeyRepeat.java src/main/java/com/sherook/tvremote/app/ImeSheetPolicy.java
javac -cp build/classes:libs/junit-4.13.2.jar -d build/test-classes $(find src/test/java -name '*.java')
java -cp "build/classes:build/test-classes:src/test/resources:libs/junit-4.13.2.jar:libs/hamcrest-core-1.3.jar" \
  org.junit.runner.JUnitCore \
  com.sherook.tvremote.ProtoTest \
  com.sherook.tvremote.MessagesTest \
  com.sherook.tvremote.IdentityTest \
  com.sherook.tvremote.SecretTest \
  com.sherook.tvremote.ServerCertInfoTest \
  com.sherook.tvremote.PairingHandshakeTest \
  com.sherook.tvremote.RemoteHandshakeTest \
  com.sherook.tvremote.RemoteBootHoldTest \
  com.sherook.tvremote.TvConnectionTest \
  com.sherook.tvremote.ThemeTest \
  com.sherook.tvremote.SettingsAndLayoutTest \
  com.sherook.tvremote.VolumeDispatchTest \
  com.sherook.tvremote.ScanWindowTest \
  com.sherook.tvremote.StatusColorTest \
  com.sherook.tvremote.TextFitTest \
  com.sherook.tvremote.DpadGeometryTest \
  com.sherook.tvremote.ImeTest \
  com.sherook.tvremote.WakeOnLanTest \
  com.sherook.tvremote.WakeRetryTest \
  com.sherook.tvremote.WakeGuardTest \
  com.sherook.tvremote.DeviceMatchTest \
  com.sherook.tvremote.TeardownTest \
  com.sherook.tvremote.PairingFlowTest \
  com.sherook.tvremote.ArpTableTest \
  com.sherook.tvremote.TypeQueueTest \
  com.sherook.tvremote.PointerSpeedTest \
  com.sherook.tvremote.KeyRepeatTest \
  com.sherook.tvremote.ImeSheetPolicyTest
