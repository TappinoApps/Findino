#!/bin/bash
# Spielt einen Teil aller Bilder durch: spieltest.sh <teil> <anzahl teile>. Ungerade Teile laufen im Querformat.
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation $(($1 % 2))
sleep 30 # Nach dem Start ist der Emulator noch eine Weile beschäftigt.
adb logcat -c
adb shell am instrument -w -e shard "$1" -e shards "$2" ch.findino.app.test/ch.findino.app.Spieltest | tee ergebnis.txt
grep -q "fehler=0" ergebnis.txt || { adb logcat -d -s AndroidRuntime:E Spieltest:E MediaPlayer:W MediaPlayerNative:W NuPlayer:W | tail -150; exit 1; }
