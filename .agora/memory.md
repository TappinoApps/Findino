# Findino – notes

- Build: `export ANDROID_HOME=/home/agora/Android/Sdk; ./gradlew assembleDebug` (JDK 17 is installed).
- Emulator in the Agora env: /dev/kvm works. AVD `findino-shots` (Pixel Tablet, 2560x1600, API 35, google_apis) was made for screenshots; start headless with `-no-window -gpu swiftshader_indirect -port 5580`. `adb root` lets `am start` open the non-exported GameActivity/StoryActivity directly (`--es mode pair --es pair hof1`, `--es mode free --es world space --ei seed 42`).
- `wm size` larger than the physical screen gives black screencaps: use a tablet AVD instead.
- README and Google Play screenshots live in `docs/store/` (PNG without alpha, phone 1080x1920, tablet 1920x1080); the workflow «Store-Bilder» (`tools/storebilder.py`) takes them from the release build.
- The repo history is about 1.2 GB: a fetch after a longer break takes minutes and prints nothing without `--progress`. Give it a long timeout.
- Testing the updater (Updater.kt): install an older release APK (`gh release download test-N`) with `adb install -r -d` in `findino-shots`, start MainActivity, tap through. Same debug key everywhere, so it installs over. Slow it with `adb emu network delay <ms>`.
- The emulator takes about 5 GB of memory in the Agora env and crashed when Gradle built next to it. Remo asked to have it stopped (2026-12-29) and tests on another computer: don't start it here without asking.
- Updater, start page sizes and release build are tested by the workflow «Update-Test» (`tools/updatetest.py`, one emulator per group on GitHub; runs on pushes to `update-nur-debug` and by hand). GitHub answers only 60 API requests an hour per address, and CI shares addresses: if "Kein Update angeboten" comes with HTTP 403 in the log, just run the job again. New emulators also download things for Google: count only downloads titled "Findino".
- Remo's own computer is Windows on ARM with WSL: no KVM and no official Android emulator there. Building works with an ARM JDK 17 and `-Pandroid.aapt2FromMavenOverride` pointing to a script that runs the x86-64 aapt2 through qemu-user.
