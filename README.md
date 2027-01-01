# Findino

Suchbild-Spiel für Kinder und Eltern als Android-App: Zwei fast gleiche Bilder liegen nebeneinander, und man tippt auf die Unterschiede. Fips, der Detektiv-Fuchs, begleitet durch das Spiel.

Diese Version ist in Kotlin geschrieben, direkt auf dem Android-Framework und ohne fremde Bibliotheken (Aufbau wie bei [Pintino](https://github.com/TappinoApps/Pintino)). Sie ersetzt die frühere Web-Version mit Capacitor.

![Suchbild «Bauernhof» mit drei gefundenen Unterschieden](docs/store/tablet-2-hof1.png)

| | |
| --- | --- |
| ![Startseite mit den Türen zu Geschichten und Suchbildern](docs/store/tablet-1-start.png) | ![Alle Suchbilder, nach Welten geordnet](docs/store/tablet-5-suchbilder.png) |
| Startseite: zwei Türen | Suchbilder, nach Welten geordnet |
| ![Karte der Geschichte «Fips im Wolkenland»](docs/store/tablet-6-geschichten.png) | ![Suchbild «Weltraum» im Nachtmodus](docs/store/tablet-8-nacht.png) |
| Geschichten in Kapiteln | Dunkler Look im Nachtmodus |

Alle Bilder für Google Play (Handy und Tablet) liegen in `docs/store`. Der Workflow «Store-Bilder» macht sie neu.

## Was drin ist

- Vier Altersstufen: Mini (3 bis 5), Kinder (6 bis 8), Profis (9 bis 12) und Eltern mit Stoppuhr
- Drei Welten: Bauernhof, Unterwasser und Weltraum, jedes Bild wird neu zusammengesetzt (gleicher Zufall wie in der Web-Version: dieselbe Zahl ergibt dasselbe Bild)
- Gemalte Suchbilder, passend zur Altersstufe
- Geschichte «Fips und die Zauberkamera» in neun Kapiteln
- Spielen zu zweit mit Namen, abwechselnd und in zwei Farben
- «Fips sucht» für die Kleinsten: ein Bild, Fips fragt «Wo ist die Ziege?», das Kind tippt darauf
- Aufgenommene Stimme von Fips; wo eine Aufnahme fehlt, liest die Sprachausgabe von Android vor
- Wörter auf Französisch oder Englisch, Sticker-Album
- Elternbereich hinter einer Rechenaufgabe: Vorlesen, Sprechtempo, Fremdsprache, automatische Tipps, Spielzeit-Grenze pro Tag, Farben (wie das Handy, hell oder dunkel)
- Heller Comic-Look am Tag, dunkler im Nachtmodus des Handys (im Elternbereich auch fest wählbar)

## Voraussetzungen

- Android 10 (API 29) oder neuer auf dem Gerät
- JDK 17 und das Android SDK (Plattform 36) zum Bauen

## Bauen

```bash
export JAVA_HOME=/pfad/zu/jdk17
export ANDROID_HOME=/pfad/zu/Android/Sdk
./gradlew assembleDebug
```

Die APK liegt danach in `app/build/outputs/apk/debug/app-debug.apk`. Statt `ANDROID_HOME` geht auch eine Datei `local.properties` mit `sdk.dir=/pfad/zu/Android/Sdk`.

Installieren auf einem angeschlossenen Handy:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Test-APK aufs Handy

Bei jedem Push auf `master` baut GitHub Actions die APK (`.github/workflows/android.yml`) und veröffentlicht sie als «Findino Test»-Version unter **Releases**. `Findino.apk` auf dem Handy herunterladen, das Installieren aus dem Browser erlauben und installieren.

Danach aktualisiert sich die Test-Version selbst: Beim Start sucht sie auf GitHub nach einer neueren, lädt sie herunter und öffnet die Installation (`app/src/debug`; von Hand im Elternbereich unter «Version»). Das gibt es nur in Debug-Builds. Der Release-Build für Google Play enthält diesen Code gar nicht (`app/src/release` hat nur leere Platzhalter) und hat weder das Recht für das Internet noch das zum Installieren (`app/src/debug/AndroidManifest.xml`).

Der Workflow «Update-Test» (`tools/updatetest.py`) prüft das im Emulator mit der echten neuesten Test-Version: herunterladen, installieren, abbrechen, drehen, App verlassen, ohne Netz. Er schaut auch, ob die Startseite in jede Grösse passt und ob der Release-Build keine Rechte hat. Fotos hängen am Lauf.

## Aufbau

| Pfad | Inhalt |
| --- | --- |
| `app/src/main/java/ch/findino/app/MainActivity.kt` | Start: zwei grosse Türen zu den Geschichten und zu den Suchbildern |
| `app/src/main/java/ch/findino/app/PicturesActivity.kt` | Alle gemalten Suchbilder, nach Welten geordnet |
| `app/src/main/java/ch/findino/app/StoryActivity.kt` | Karte der Geschichte mit den neun Kapiteln |
| `app/src/main/java/ch/findino/app/GameActivity.kt` | Das Spiel: Leiste, zwei Bilder, Fips mit Sprechblase, Tipps, Stoppuhr, Gewonnen-Fenster |
| `app/src/main/java/ch/findino/app/SeekActivity.kt`, `Seek.kt` | Das Spiel «Fips sucht» und seine Bilder (`assets/levels/sucht.json`, geprüft mit `tools/sucht_pruefen.py`) |
| `app/src/main/java/ch/findino/app/Screens.kt` | Gemeinsame Fenster: Sticker-Album, Eltern-Rechenaufgabe, Elternbereich, Pause |
| `app/src/main/java/ch/findino/app/Rules.kt` | Altersstufen, Geschichte, feste Sätze, Bilder zusammensetzen, Unterschiede beschreiben |
| `app/src/main/java/ch/findino/app/Figures.kt` | Die 22 Figuren (Huhn, Schwein, Fisch, Rakete, Wusel …) |
| `app/src/main/java/ch/findino/app/Worlds.kt` | Die drei Welten mit ihren Hintergründen |
| `app/src/main/java/ch/findino/app/Svg.kt` | SVG-Pfade lesen und zeichnen, Farben, Zufallszahlen |
| `app/src/main/java/ch/findino/app/SceneView.kt` | Ein Suchbild mit Kreisen, Tipp-Ring und Fehltipps; Anordnung der beiden Bilder |
| `app/src/main/java/ch/findino/app/Art.kt` | Fips, Wusel, Sticker, Sterne und Symbole |
| `app/src/main/java/ch/findino/app/Comic.kt` | Comic-Look: Farben, Schriften, Rahmen mit hartem Schatten, Sprechblase |
| `app/src/main/java/ch/findino/app/Voice.kt` | Stimme (Aufnahmen, sonst Sprachausgabe) und die kleinen Töne |
| `app/src/debug/java/ch/findino/app/` | Nur in Debug-Builds: Update der Test-Version aus den GitHub-Releases (`Updater.kt`) und seine Fenster (`Updates.kt`) |
| `app/src/main/java/ch/findino/app/Store.kt` | Was das Spiel sich merkt: Sticker, Bestzeiten, Fortschritt, Einstellungen |
| `app/src/main/assets/levels/` | Gemalte Bildpaare und `levels.json` mit den Trefferflächen |
| `app/src/main/assets/audio/` | Aufnahmen der Sätze und `clips.json` |
| `app/src/main/assets/fonts/` | Schriften Baloo 2 und Bangers (SIL Open Font License) |
| `tools/` | Werkzeuge für Aufnahmen (ElevenLabs) und gemalte Bildpaare |

## Stimmen und Bildpaare

Die Workflows «Stimmen aufnehmen» und «Aufnahmen übernehmen» legen die Aufnahmen in `app/src/main/assets/audio` ab, `tools/bildpaar.py` die gemalten Bilder in `app/src/main/assets/levels`. Danach baut der Android-Workflow automatisch eine neue Test-APK.

## Google Play

Google Play braucht ein App-Bundle, signiert mit einem privaten Upload-Schlüssel. Den Schlüssel einmal erstellen (`upload.jks` und Passwörter gut aufbewahren; sie werden von git ignoriert), dann `keystore.properties` aus `keystore.properties.example` ausfüllen:

```bash
keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
cp keystore.properties.example keystore.properties   # Passwörter eintragen
./gradlew bundleRelease
```

Das Bundle liegt in `app/build/outputs/bundle/release/app-release.aab`. Für jeden Upload `versionCode` in `app/build.gradle.kts` erhöhen. In CI gehen statt `keystore.properties` auch die Umgebungsvariablen `FINDINO_UPLOAD_*`.

## Bekannte Grenzen

- Der Rätsel-Baukasten («Eigene Rätsel») ist nicht dabei; er war auch in der Web-Version ausgeblendet.
- Die KI-Stimme von Claude aus der Web-Version gibt es in der App nicht; es sprechen die Aufnahmen und die Sprachausgabe von Android.
- Test-APKs sind Debug-Builds, signiert mit dem Debug-Schlüssel in diesem Repository.
