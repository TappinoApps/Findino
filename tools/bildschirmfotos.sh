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
adb shell input tap 540 1700; foto bilder 5
adb shell input swipe 540 1900 540 500 400; foto bilder2 3
adb shell input keyevent BACK
adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity; sleep 3; adb shell cmd window user-rotation lock 1; foto menu_quer 7
adb shell cmd window user-rotation lock 0
# Kleines Handy wie das Galaxy S25 (360 dp breit).
adb shell wm density 480; adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity; foto menu_schmal 7
adb shell wm density reset
adb shell am start -W -n $P/.StoryActivity; foto geschichte
for i in 1 2 3 4 5 6 7 8 9 10 11 12; do adb shell input swipe 540 2000 540 200 200; done; foto geschichte2 3
sucht() { adb shell am force-stop $P; adb shell am start -W -n $P/.SeekActivity --es picture "$2"; foto "$1" 7; }
sucht sucht_hof1 hof1
adb shell input tap 60 1100; foto sucht_daneben 1
foto sucht_tipp 23
sucht sucht_hof6 hof6
spiel hoch_zug1 pair zug1
adb shell settings put system user_rotation 1
spiel zug3 pair zug3
spiel zug6 pair zug6
spiel zug12 pair zug12
spiel zug9 pair zug9
adb shell cmd window user-rotation lock 1; sleep 2
sucht sucht_quer stadt11
spiel kapitel82 story zug1 81
adb shell settings put system user_rotation 0

adb logcat -d -s AndroidRuntime:E > fotos/abstuerze.txt
! grep -q "FATAL" fotos/abstuerze.txt
