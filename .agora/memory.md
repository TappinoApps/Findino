# Findino – notes

- Build: `export ANDROID_HOME=/home/agora/Android/Sdk; ./gradlew assembleDebug` (JDK 17 is installed).
- Emulator in the Agora env: /dev/kvm works. AVD `findino-shots` (Pixel Tablet, 2560x1600, API 35, google_apis) was made for screenshots; start headless with `-no-window -gpu swiftshader_indirect -port 5580`. `adb root` lets `am start` open the non-exported GameActivity/StoryActivity directly (`--es mode pair --es pair hof1`, `--es mode free --es world space --ei seed 42`).
- `wm size` larger than the physical screen gives black screencaps: use a tablet AVD instead.
- README screenshots live in `docs/screenshots/` (1280x800 JPEG, status bar via SystemUI demo mode 9:30).
