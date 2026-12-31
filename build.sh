#!/bin/sh
# build.sh [all]: the app, build/multi-android.apk. VARIANT=debug: one that adb's run-as may look into, never to be given to others. all: the runtime, the drivers and Android's side first; without it only the app is made from what is there. Mesa and the security chip are built by hand once: docs/building.md
set -e; cd "$(dirname "$0")"; . tools/env.sh
if [ "$1" = all ]; then sh runtime/build.sh; sh drivers/build.sh; sh native/build.sh; fi
need "Turnip, drivers/mesa/mesa.sh" build/vulkan.tu.so; need "PanVK, drivers/mali/mali.sh" build/vulkan.mali.so; need "the security chip, chip/build.sh" build/chip/libhuks_ca_hdi.z.so; need "the runtime, build.sh all" build/msh
# Android takes a new build only with the key of the one before; with another it wants the app removed first, and every container's data with it. Keep the key.
# MULTIANDROID_KEY, MULTIANDROID_KEY_ALIAS and the passphrase in the file MULTIANDROID_KEY_PASS_FILE (or in MULTIANDROID_KEY_PASS) name the real one; without them, and for VARIANT=debug, it is build/debug.jks, made here
V=${VARIANT:-release}; [ "$V" != debug ] || unset MULTIANDROID_KEY MULTIANDROID_KEY_ALIAS MULTIANDROID_KEY_PASS MULTIANDROID_KEY_PASS_FILE
if [ -n "$MULTIANDROID_KEY" ]; then need "the key" "$MULTIANDROID_KEY"; [ -z "$MULTIANDROID_KEY_PASS_FILE" ] || { need "the key's passphrase" "$MULTIANDROID_KEY_PASS_FILE"; MULTIANDROID_KEY_PASS=$(cat "$MULTIANDROID_KEY_PASS_FILE"); }; export MULTIANDROID_KEY MULTIANDROID_KEY_ALIAS=${MULTIANDROID_KEY_ALIAS:-multiandroid} MULTIANDROID_KEY_PASS; fi
[ -n "$MULTIANDROID_KEY" ] || export MULTIANDROID_KEY=$PWD/build/debug.jks; [ -f "$MULTIANDROID_KEY" ] || "${JAVA_HOME:+$JAVA_HOME/bin/}keytool" -genkeypair -keystore "$MULTIANDROID_KEY" -storepass android -keypass android -alias msh -keyalg RSA -keysize 2048 -validity 9000 -dname CN=Multi-Android > /dev/null 2>&1
case $V in release) T=Release;; debug) T=Debug;; *) echo "VARIANT is release or debug"; exit 1;; esac
J=build/jni/arm64-v8a; mkdir -p $J build/assets; sh tools/pack.sh build/assets/msh.bin; cp build/msh $J/libmsh.so; cp build/lib/lib*.so $J/; sh tools/fetch_engines.sh
python3 tools/windows_runtime.py
python3 tools/aemu.py
python3 tools/idroid.py
rm -rf build/gradle/app/outputs/apk build/gradle/app/intermediates/incremental/package$T # Gradle otherwise puts changed parts into the old file and leaves holes of many megabytes
if ! ./gradlew --console=plain -q :shared:jvmTest :app:testDebugUnitTest :app:assemble$T; then
  for f in build/gradle/app/test-results/testDebugUnitTest/TEST-*.xml; do [ -f "$f" ] || continue; grep -E '<testcase|<failure' "$f" | grep -B1 '<failure' | sed 's/classname="[^"]*"//; s/time="[^"]*"//'; done
  exit 1
fi
cp build/gradle/app/outputs/apk/$V/app-$V.apk build/multi-android.apk; ls -la build/multi-android.apk
