# Bauen und Ausführen aus dem Quellcode: Stud.App Android

**Deutsch** · [English](#english)

Diese Anleitung baut die Android-App aus dem Quellcode und installiert sie auf
einem Emulator oder Gerät. Zum Bauen sind weder Account noch Secret oder
API-Schlüssel nötig.

---

## Voraussetzungen

- **JDK 21** (die Gradle-Daemon-Toolchain ist in
  `gradle/gradle-daemon-jvm.properties` festgelegt und wird bei Bedarf
  automatisch geladen).
- **Android SDK** mit der Plattform **API 37.1** (`compileSdk`). Die App läuft ab
  Android 13 (API 33).
  Am einfachsten über **Android Studio**; die SDK-Kommandozeilen-Tools gehen auch.
- **Git LFS** für die Referenzbilder der Snapshot-Tests.
- Ein **Emulator** (API 33 oder neuer) oder ein physisches Gerät mit
  USB-Debugging.
- Für einen Debug-Build ist kein Netzzugang zu einer Hochschule nötig: Die App
  startet bei der Hochschul-Auswahl. Zum Anmelden braucht es eine
  Stud.IP-Instanz (6.0 oder neuer) mit aktiviertem Plugin `app-connect`, am
  besten 1.3.1 oder neuer.

---

## Code holen

```bash
git clone https://github.com/sys-cr/studapp-android.git
cd studapp-android
git lfs install && git lfs pull
```

### Gradle auf das Android SDK zeigen

Lege im Projekt-Root eine `local.properties` mit dem Pfad zu deinem SDK an
(Android Studio schreibt sie beim ersten Öffnen automatisch):

```properties
sdk.dir=/pfad/zum/Android/sdk
```

`local.properties` wird bewusst **nicht** eingecheckt; sie ist
maschinenspezifisch und enthält keine Secrets.

---

## Build

```bash
./gradlew :app:assembleDebug
```

Der erste Build lädt die Gradle-Distribution, die Kotlin-Toolchain und die
Abhängigkeiten. Die entstehende APK liegt unter
`app/build/outputs/apk/debug/app-debug.apk`.

## Installieren & starten

Mit laufendem Emulator oder verbundenem Gerät:

```bash
./gradlew :app:installDebug
```

Danach **Stud.App** aus dem Launcher starten. Der erste Bildschirm verbindet die
App mit einer Stud.IP-Instanz mit dem Plugin `app-connect`: den QR-Code aus
*Profil → Einstellungen → Stud.App Verbindung* in Stud.IP scannen oder die
Adresse der Instanz eingeben und im Browser anmelden. Die App enthält keine
Liste von Standorten.

Für ein lokales Stud.IP (etwa auf Port 8032)
`studip.dev.baseUrl=http://localhost:8032` in der eigenen
`~/.gradle/gradle.properties` oder einer nicht versionierten `local.properties`
setzen; Debug-Builds bieten es dann auf dem Verbinden-Bildschirm an. Den Port
mit `adb reverse tcp:8032 tcp:8032` an den Emulator weiterreichen. Unverschlüsseltes
http gilt nur für `localhost` und `127.0.0.1` und nur in Debug-Builds.

---

## Release-Build

```bash
./gradlew :app:assembleRelease   # APK;  :app:bundleRelease für ein App-Bundle
```

Ohne `keystore.properties` entsteht eine **unsignierte** Datei, die sich nicht installieren
lässt. Für eine installierbare Fassung kopierst du `keystore.properties.example` nach
`keystore.properties` und trägst deinen eigenen Schlüssel ein; wie du ihn anlegst, steht in
der Datei.

Eine Hochschule kann in `app-connect` verlangen, dass sich nur die Stud.App aus Google Play
verbindet. Selbst gebaute Fassungen, auch Debug-Builds, lehnt ein solcher Standort ab.

---

## Konfiguration & Secrets

- **Keine Build-Secrets.** Die App ist ein öffentlicher OAuth-2.0-Client und
  liefert **kein** Client-Secret aus. OAuth-Endpunkte und Client-ID
  gehören zum jeweiligen Standort und werden von dessen Stud.IP-Plugin
  `app-connect` über dessen Discovery-Route bereitgestellt.
- **Die OAuth-Redirect-URI ist `de.studapp2.open:/oauth2/callback`.** Das Schema
  `de.studapp2.open` wird über einen
  Gradle-Manifest-Platzhalter ins Manifest verdrahtet; für einen Debug-Build musst
  du es nicht konfigurieren.
- **Tokens** aus dem Login liegen verschlüsselt (AES-GCM) in den App-Einstellungen;
  der Schlüssel bleibt im Android-Keystore und ist nicht exportierbar. Nichts Sensibles wird ins Git geschrieben.
- Wer einen Release-Build signiert, hält Keystore-Zugangsdaten in einer lokalen
  `keystore.properties` (gitignored) oder in CI-Secrets, niemals im Repository.

---

## Nützliche Befehle

```bash
./gradlew :app:assembleDebug     # Debug-APK bauen
./gradlew :app:installDebug      # auf laufendem Emulator/Gerät installieren
./gradlew ktlintCheck            # Lint;  ktlintFormat zum Auto-Fix
./gradlew lint                   # Android Lint
```

---

## Fehlerbehebung

- **`SDK location not found`**: `local.properties` mit `sdk.dir=...` anlegen
  (siehe oben) oder das Projekt einmal in Android Studio öffnen.
- **Falsche Java-Version**: Sicherstellen, dass ein JDK 21 verfügbar ist; die
  Gradle-Toolchain nimmt es auf. `./gradlew --version` zeigt die genutzte JVM.
- **Kein Gerät für `installDebug`**: Einen Emulator (API 33+) starten oder ein
  Gerät mit aktiviertem USB-Debugging verbinden.

Siehe auch: [`../dev/README.md`](../dev/README.md)
(Architektur und Modul-Schnitt).

## English

This guide builds the Android app from source and installs it on an emulator or a
device. No account, secret or API key is required to build.

---

### Prerequisites

- **JDK 21** (the Gradle daemon toolchain is pinned in
  `gradle/gradle-daemon-jvm.properties` and downloaded automatically if needed).
- **Android SDK** with platform **API 37.1** (`compileSdk`). The app runs on
  Android 13 (API 33) and later.
  Easiest via **Android Studio**; the command-line SDK tools work too.
- **Git LFS** for the reference images of the snapshot tests.
- An **emulator** (API 33 or newer) or a physical device with USB debugging.
- No network access to a university is needed for a debug build: the app starts
  at the university picker. Signing in needs a Stud.IP instance (6.0 or later)
  with the `app-connect` plugin enabled, preferably 1.3.1 or later.

---

### Get the code

```bash
git clone https://github.com/sys-cr/studapp-android.git
cd studapp-android
git lfs install && git lfs pull
```

#### Point Gradle at the Android SDK

Create a `local.properties` file in the project root with the path to your SDK
(Android Studio writes this for you on first open):

```properties
sdk.dir=/path/to/Android/sdk
```

`local.properties` is intentionally **not** committed: it is machine-specific and
contains no secrets.

---

### Build

```bash
./gradlew :app:assembleDebug
```

The first build downloads the Gradle distribution, the Kotlin toolchain and the
dependencies. The resulting APK is written to
`app/build/outputs/apk/debug/app-debug.apk`.

### Install & run

With an emulator running or a device connected:

```bash
./gradlew :app:installDebug
```

Then launch **Stud.App** from the launcher. The first screen connects the app
to a Stud.IP instance with the `app-connect` plugin: scan the QR code from
*Profile → Settings → Stud.App connection* in Stud.IP, or enter the instance's
address and sign in in the browser. The app contains no list of sites.

For a local Stud.IP (for example on port 8032) set
`studip.dev.baseUrl=http://localhost:8032` in your own
`~/.gradle/gradle.properties` or an untracked `local.properties`; debug builds
then offer it on the connect screen. Forward the port to an emulator with
`adb reverse tcp:8032 tcp:8032`. Plain http is accepted only for `localhost`
and `127.0.0.1`, and only in debug builds.

---

### Release build

```bash
./gradlew :app:assembleRelease   # APK;  :app:bundleRelease for an app bundle
```

Without `keystore.properties` the result is **unsigned** and cannot be installed. For an
installable build, copy `keystore.properties.example` to `keystore.properties` and enter a key
of your own; the file explains how to create one.

A university can require in `app-connect` that only the Stud.App from Google Play connects.
Such a site refuses builds of your own, debug builds included.

---

### Configuration & secrets

- **No build-time secrets.** The app is a public OAuth 2.0 client and ships **no**
  client secret. OAuth endpoints and the client ID belong to
  each site and are provided by its Stud.IP plugin `app-connect` through its
  discovery route.
- **The OAuth redirect URI is `de.studapp2.open:/oauth2/callback`.** The scheme
  `de.studapp2.open` is wired into the
  manifest via a Gradle manifest placeholder; you do not need to configure it for
  a debug build.
- **Tokens** obtained at login are stored encrypted (AES-GCM) in the app's
  preferences, with a non-exportable key held in the Android Keystore. Nothing sensitive is written to git.
- If you sign a release build, keystore credentials live in a local
  `keystore.properties` (gitignored) or in CI secrets, never in the repository.

---

### Useful commands

```bash
./gradlew :app:assembleDebug     # build the debug APK
./gradlew :app:installDebug      # install on a running emulator/device
./gradlew ktlintCheck            # lint;  ktlintFormat to auto-fix
./gradlew lint                   # Android Lint
```

---

### Troubleshooting

- **`SDK location not found`**: create `local.properties` with `sdk.dir=...` (see
  above), or open the project once in Android Studio.
- **Wrong Java version**: ensure a JDK 21 is available; the Gradle toolchain will
  pick it up. `./gradlew --version` shows the JVM in use.
- **No device found for `installDebug`**: start an emulator (API 33+) or connect
  a device with USB debugging enabled.

See also: [`../dev/README.md#english`](../dev/README.md#english)
(architecture and module layout).
