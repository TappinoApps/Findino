#!/bin/bash
# Startet die App im Emulator, öffnet einige Bilder und macht Bildschirmfotos nach fotos/. Bricht ab, wenn die App abstürzt.
mkdir -p fotos
P=ch.findino.app
adb root; sleep 3; adb wait-for-device
adb install -r Findino.apk
adb shell settings put system accelerometer_rotation 0
adb shell settings put global window_animation_scale 0
adb shell settings put secure immersive_mode_confirmations confirmed
adb logcat -c

foto() { sleep "${2:-6}"; adb exec-out screencap -p > "fotos/$1.png"; }
spiel() { adb shell am force-stop $P; adb shell am start -W -n $P/.GameActivity --es mode "$2" --es pair "$3" --ei chapter "${4:--1}"; foto "$1" 7; }

adb shell settings put system user_rotation 0
adb shell am start -W -n $P/.MainActivity; foto menu 8
adb shell input swipe 540 1900 540 500 400; foto menu2 3
adb shell am start -W -n $P/.StoryActivity; foto geschichte
adb shell input swipe 540 2000 540 200 200; adb shell input swipe 540 2000 540 200 200; adb shell input swipe 540 2000 540 200 200; foto geschichte2 3
spiel hoch_winter1 pair winter1
adb shell settings put system user_rotation 1
spiel winter4 pair winter4
spiel wolk15 pair wolk15
spiel stern5 pair stern5
spiel meer13 pair meer13
spiel kapitel28 story winter1 27

adb logcat -d -s AndroidRuntime:E > fotos/abstuerze.txt
! grep -q "FATAL" fotos/abstuerze.txt
