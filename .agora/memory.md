# Findino – notes

- Build: `export ANDROID_HOME=/home/agora/Android/Sdk; ./gradlew assembleDebug` (JDK 17 is installed).
- Emulator in the Agora env: /dev/kvm works. AVD `findino-shots` (Pixel Tablet, 2560x1600, API 35, google_apis) was made for screenshots; start headless with `-no-window -gpu swiftshader_indirect -port 5580`. `adb root` lets `am start` open the non-exported GameActivity/StoryActivity directly (`--es mode pair --es pair hof1`, `--es mode free --es world space --ei seed 42`).
- `wm size` larger than the physical screen gives black screencaps: use a tablet AVD instead.
- README screenshots live in `docs/screenshots/` (1280x800 JPEG, status bar via SystemUI demo mode 9:30).
- The repo history is about 1.2 GB: a fetch after a longer break takes minutes and prints nothing without `--progress`. Give it a long timeout.
- Testing the updater (Updater.kt): install an older release APK (`gh release download test-N`) with `adb install -r -d` in `findino-shots`, start MainActivity, tap through. Same debug key everywhere, so it installs over. Slow it with `adb emu network delay <ms>`.
- The emulator takes about 5 GB of memory in the Agora env and crashed when Gradle built next to it. Remo asked to have it stopped (2026-12-29) and tests on another computer: don't start it here without asking.
