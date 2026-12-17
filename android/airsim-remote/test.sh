#!/bin/sh
set -eu

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
SDK=${ANDROID_SDK_ROOT:-/opt/homebrew/share/android-commandlinetools}
JAVA_HOME=${JAVA_HOME:-/opt/homebrew/opt/openjdk/libexec/openjdk.jdk/Contents/Home}
export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"
OUT="$ROOT/build/jvm-test"
CRYPTO_JAR=$(sh "$ROOT/crypto-dependency.sh")
JSON_JAR=$(sh "$ROOT/json-dependency.sh")

rm -rf "$OUT"
mkdir -p "$OUT"
"$JAVA_HOME/bin/javac" --release 17 -cp "$CRYPTO_JAR:$JSON_JAR" -d "$OUT" \
  "$ROOT/src/com/airsim/remote/PairingCrypto.java" \
  "$ROOT/src/com/airsim/remote/VoWLANAuth.java" \
  "$ROOT/src/com/airsim/remote/RemoteHost.java" \
  "$ROOT/src/com/airsim/remote/AirSIMApi.java" \
  "$ROOT/src/com/airsim/remote/RelayApi.java" \
  "$ROOT/src/com/airsim/remote/CloudIdentity.java" \
  "$ROOT/src/com/airsim/remote/AdaptiveLayout.java" \
  "$ROOT/src/com/airsim/remote/E2ESMS.java" \
  "$ROOT/src/com/airsim/remote/UpdateChecker.java" \
  "$ROOT/src/com/airsim/remote/WavWriter.java" \
  "$ROOT/src/com/airsim/remote/PairingClient.java" \
  "$ROOT/test/com/airsim/remote/RemoteProtocolTests.java" \
  "$ROOT/test/com/airsim/remote/RemoteIntegrationTests.java" \
  "$ROOT/test/com/airsim/remote/CloudIdentityTests.java" \
  "$ROOT/test/com/airsim/remote/AdaptiveLayoutTests.java" \
  "$ROOT/test/com/airsim/remote/E2ESMSTests.java" \
  "$ROOT/test/com/airsim/remote/UpdateCheckerTests.java" \
  "$ROOT/test/com/airsim/remote/WavWriterTests.java" \
  "$ROOT/test/com/airsim/remote/RelayApiTests.java" \
  "$ROOT/test/com/airsim/remote/FakeHostMain.java"
"$JAVA_HOME/bin/java" -cp "$OUT:$CRYPTO_JAR:$JSON_JAR" \
  com.airsim.remote.RemoteProtocolTests
"$JAVA_HOME/bin/java" -cp "$OUT:$CRYPTO_JAR:$JSON_JAR" \
  com.airsim.remote.CloudIdentityTests
"$JAVA_HOME/bin/java" -cp "$OUT:$CRYPTO_JAR:$JSON_JAR" \
  com.airsim.remote.AdaptiveLayoutTests
"$JAVA_HOME/bin/java" -cp "$OUT:$CRYPTO_JAR:$JSON_JAR" \
  com.airsim.remote.E2ESMSTests
"$JAVA_HOME/bin/java" -cp "$OUT:$CRYPTO_JAR:$JSON_JAR" \
  com.airsim.remote.UpdateCheckerTests
"$JAVA_HOME/bin/java" -cp "$OUT:$CRYPTO_JAR:$JSON_JAR" \
  com.airsim.remote.WavWriterTests
"$JAVA_HOME/bin/java" -cp "$OUT:$CRYPTO_JAR:$JSON_JAR" \
  com.airsim.remote.RelayApiTests
"$JAVA_HOME/bin/java" -cp "$OUT:$CRYPTO_JAR:$JSON_JAR" \
  com.airsim.remote.RemoteIntegrationTests

AIRSIM_ANDROID_BUILD_VARIANT=debug "$ROOT/build.sh" >/tmp/airsim-remote-build.log
APK="$ROOT/build/android/AirSIM.apk"
AAPT2="$SDK/build-tools/35.0.0/aapt2"
BADGING=$("$AAPT2" dump badging "$APK")
case "$BADGING" in
  *"package: name='com.airsim.remote'"*) ;;
  *) echo "FAIL: unexpected remote package id" >&2; exit 1 ;;
esac
case "$BADGING" in
  *"minSdkVersion:'29'"*) ;;
  *) echo "FAIL: remote APK minSdk must be 29" >&2; exit 1 ;;
esac
case "$BADGING" in
  *"targetSdkVersion:'35'"*) ;;
  *) echo "FAIL: remote APK targetSdk must be 35" >&2; exit 1 ;;
esac
MANIFEST=$("$AAPT2" dump xmltree --file AndroidManifest.xml "$APK")
for expected in \
  "android.permission.FOREGROUND_SERVICE_REMOTE_MESSAGING" \
  "android.permission.FOREGROUND_SERVICE_MICROPHONE" \
  "android.permission.RECORD_AUDIO" \
  "android.permission.POST_NOTIFICATIONS" \
  "android.permission.USE_FULL_SCREEN_INTENT" \
  "android.permission.REQUEST_INSTALL_PACKAGES" \
  "android.permission.FOREGROUND_SERVICE_DATA_SYNC"; do
  case "$MANIFEST" in
    *"$expected"*) ;;
    *) echo "FAIL: remote APK lacks $expected" >&2; exit 1 ;;
  esac
done
case "$MANIFEST" in
  *'".RemoteConnectionService"'*) ;;
  *) echo "FAIL: remote poll service missing" >&2; exit 1 ;;
esac
case "$MANIFEST" in
  *"foregroundServiceType(0x01010599)=0x00000200"*) ;;
  *) echo "FAIL: remote poll service must use remoteMessaging" >&2; exit 1 ;;
esac
case "$MANIFEST" in
  *'".CallAudioService"'*) ;;
  *) echo "FAIL: remote audio service missing" >&2; exit 1 ;;
esac
case "$MANIFEST" in
  *"foregroundServiceType(0x01010599)=0x00000280"*) ;;
  *) echo "FAIL: remote audio service must use microphone|remoteMessaging" >&2; exit 1 ;;
esac
case "$MANIFEST" in
  *'".UpdateService"'*) ;;
  *) echo "FAIL: update download service missing" >&2; exit 1 ;;
esac
case "$MANIFEST" in
  *"foregroundServiceType(0x01010599)=0x00000001"*) ;;
  *) echo "FAIL: update service must use dataSync" >&2; exit 1 ;;
esac
case "$MANIFEST" in
  *'".UpdateInstallReceiver"'*) ;;
  *) echo "FAIL: update install receiver missing" >&2; exit 1 ;;
esac
case "$MANIFEST" in
  *'".RecordingsActivity"'*) ;;
  *) echo "FAIL: recordings activity missing" >&2; exit 1 ;;
esac
if grep -qE 'canRequestPackageInstalls\(\)|ACTION_MANAGE_UNKNOWN_APP_SOURCES' \
    "$ROOT/src/com/airsim/remote/UpdateManager.java"; then
  echo "FAIL: update flow must leave install permission to the system installer" >&2
  exit 1
fi
for foldable_attr in \
  "resizeableActivity" \
  "configChanges" \
  "screenSize" \
  "smallestScreenSize" \
  "screenLayout"; do
  if ! grep -q "$foldable_attr" "$ROOT/AndroidManifest.xml"; then
    echo "FAIL: foldable manifest attribute missing: $foldable_attr" >&2
    exit 1
  fi
done
echo "AirSIM remote tests passed: $APK"
