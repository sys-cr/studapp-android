# Stud.App: Android

**Deutsch** · [English](#english)

[![Build](../../actions/workflows/ci.yml/badge.svg)](../../actions/workflows/ci.yml)
[![License: GPL-3.0-or-later](https://img.shields.io/badge/license-GPL--3.0--or--later-blue.svg)](LICENSES/GPL-3.0-or-later.txt)

Stud.App ist eine kostenlose, quelloffene native App für die Lernplattform
Stud.IP, für iOS und Android. Sie verbindet sich mit der
Stud.IP-Instanz der eigenen Hochschule, über die JSON:API mit OAuth 2.0 und
PKCE; nur den Speiseplan lädt sie, wenn die Hochschule ihn anbietet, von OpenMensa.
Alles Standortspezifische (Anmelde-Client, Erscheinungsbild, Links und
verfügbare Funktionen) liefert das Stud.IP-Plugin `app-connect`. Es gibt
keinen zentralen Server, kein Konto, kein Tracking und keine Käufe.

## Funktionen

Veranstaltungen und Vorlesungsverzeichnis, Stundenplan und Termine, Dateien mit
Documents-Provider, Dokumentenscanner mit Texterkennung, Courseware, Forum, Ankündigungen,
Nachrichten, Blubber-Chat, Mensa-Speiseplan, Datenexport, Startbildschirm-Widget und Aktualisierung im Hintergrund mit lokalen
Mitteilungen. Welche Funktionen erscheinen, entscheidet die jeweilige
Hochschule.

## Voraussetzungen

- Android Studio (aktuelle stabile Fassung), JDK 21 (siehe
  [`docs/install`](docs/install/README.md))
- Android 13 (API 33) oder neuer
- Eine Stud.IP-Instanz (6.0 oder neuer) mit aktiviertem `app-connect`, am besten
  1.3.1 oder neuer (siehe [`docs/admin`](docs/admin/README.md#version-von-app-connect))

## Bauen und testen

```bash
git lfs install && git lfs pull   # Referenzbilder der Snapshot-Tests
./gradlew assembleDebug
./gradlew test
./gradlew connectedAndroidTest
```

Die vollständige Anleitung steht in
[`docs/install`](docs/install/README.md).

## Aufbau

```
app/              Kompositionswurzel, Schale, Abhängigkeiten (Koin)
core/             Domäne, Funktionsschlüssel, Rollenauflösung, Repository-Verträge
ui/               Design-System und Komponenten
data/             net, jsonapi, auth, persistence, sync, mensa, testing (nur für Tests)
feature/          ein Modul je Funktionsbereich
baselineprofile/  Erzeugung des Baseline-Profils
docs/             Anwender-, Installations-, Entwickler- und Betreiberdokumentation
scripts/          Prüfskript
```

Jedes Modul trägt zusätzlich ein eigenes README mit seiner Abgrenzung.

## Dokumentation

| Bereich | Handbuch |
|---|---|
| Anwender-Handbuch | [`docs/user`](docs/user/README.md) |
| Aus dem Quellcode bauen | [`docs/install`](docs/install/README.md) |
| Entwickler-Handbuch | [`docs/dev`](docs/dev/README.md) |
| Hinweise für Betreiber (`app-connect`) | [`docs/admin`](docs/admin/README.md) |

Jedes Handbuch führt den deutschen Text zuerst, den englischen darunter.

Änderungen stehen in [`CHANGELOG.md`](CHANGELOG.md).

## Verwandte Repositories

| Repository | Zweck |
|---|---|
| `studapp-ios` | iOS-App (Swift, SwiftUI) |
| `studapp-android` | Android-App (Kotlin, Jetpack Compose) |
| `app-connect` | Stud.IP-Plugin mit Discovery, Feature-Registry und OAuth2-Client |

## Mitmachen

Beiträge sind willkommen; bitte lies [`CONTRIBUTING.md`](CONTRIBUTING.md). Jeder
Commit braucht eine `Signed-off-by`-Zeile (Developer Certificate of Origin 1.1).

## Sicherheit

Schwachstellen bitte vertraulich melden, wie in [`SECURITY.md`](SECURITY.md)
beschrieben.

## Lizenz

GNU GPL-3.0-or-later **mit Zusatzbedingungen nach Abschnitt 7** (siehe
[`LICENSES/GPL-3.0-or-later.txt`](LICENSES/GPL-3.0-or-later.txt) und
[`SUPPLEMENTAL-TERMS.txt`](SUPPLEMENTAL-TERMS.txt)) und mit einer zusätzlichen Erlaubnis für die
Verbreitung über Google Play, siehe [`LICENSE.STORE-EXCEPTION.md`](LICENSE.STORE-EXCEPTION.md).
Die Dokumentation steht unter denselben Bedingungen.

Die Zusatzbedingungen verlangen, dass die rechtlichen Hinweise der App
(„Appropriate Legal Notices“ der GPL) die Nennung „Stud.App von Bodo Steffen“
und den Lizenzhinweis behalten, auch in geänderten oder eingebetteten Fassungen;
Wortlaut, Ort und Gestaltung sind frei. Geänderte Fassungen sind als solche zu
kennzeichnen. Stud.App zeigt die Hinweise unter **Einstellungen › Über**: Autor und
Copyright, die Lizenz mit ihren Zusatzbedingungen, das Recht zur Weitergabe,
den Ausschluss der Gewährleistung und die mitgelieferten Lizenztexte.

Fremdkomponenten und ihre Lizenzen: [`THIRD-PARTY-NOTICES`](THIRD-PARTY-NOTICES).
Beiträge: [`CONTRIBUTING.md`](CONTRIBUTING.md). Sicherheitsmeldungen:
[`SECURITY.md`](SECURITY.md).

## Autor

Entwickelt von **Bodo Steffen**. Quellcode:
<https://github.com/sys-cr/studapp-android>

## English

Stud.App is a free, open-source native app for the Stud.IP learning
platform on iOS and Android. It connects to the Stud.IP instance of your
university, using the JSON:API with OAuth 2.0 and PKCE; only the canteen menu, where the
university offers it, comes from OpenMensa. Everything
site-specific (sign-in client, branding, links and available features) is
provided by the Stud.IP plugin `app-connect`. There is no central server, no
account, no tracking and no in-app purchase.

### Features

Courses and course catalogue, timetable and events, files with document provider, document
scanner with text recognition, Courseware, forum, announcements, messages, Blubber chat, canteen
menu, data export, home-screen widget, and background
refresh with local notifications. The set of features depends on
what your university enables.

### Requirements

- Android Studio (current stable release), JDK 21 (see
  [`docs/install`](docs/install/README.md#english))
- Android 13 (API 33) or later
- A Stud.IP instance (6.0 or later) with `app-connect` enabled, preferably 1.3.1
  or later (see [`docs/admin`](docs/admin/README.md#version-of-app-connect))

### Build and test

```bash
git lfs install && git lfs pull   # reference images of the snapshot tests
./gradlew assembleDebug
./gradlew test
./gradlew connectedAndroidTest
```

Full walkthrough: [`docs/install`](docs/install/README.md#english).

### Structure

```
app/              composition root, shell, dependency injection (Koin)
core/             domain, feature keys, role resolution, repository contracts
ui/               design system and components
data/             net, jsonapi, auth, persistence, sync, mensa, testing (tests only)
feature/          one module per feature
baselineprofile/  baseline-profile generation
docs/             user, install, developer and administrator documentation
scripts/          check script
```

Each module also carries a README of its own with its boundary.

### Documentation

| Section | Guide |
|---|---|
| User guide | [`docs/user`](docs/user/README.md#english) |
| Build from source | [`docs/install`](docs/install/README.md#english) |
| Developer guide | [`docs/dev`](docs/dev/README.md#english) |
| Administrator notes (`app-connect`) | [`docs/admin`](docs/admin/README.md#english) |

Each guide carries the German text first and the English below it.

Changes are recorded in [`CHANGELOG.md`](CHANGELOG.md).

### Related repositories

| Repository | Purpose |
|---|---|
| `studapp-ios` | iOS app (Swift, SwiftUI) |
| `studapp-android` | Android app (Kotlin, Jetpack Compose) |
| `app-connect` | Stud.IP plugin providing discovery, feature registry and OAuth2 client |

### Contributing

Contributions are welcome. Please read [`CONTRIBUTING.md`](CONTRIBUTING.md).
Every commit needs a `Signed-off-by` line (Developer Certificate of Origin 1.1).

### Security

Please report vulnerabilities privately as described in [`SECURITY.md`](SECURITY.md).

### License

GNU GPL-3.0-or-later **with additional terms under section 7** (see
[`LICENSES/GPL-3.0-or-later.txt`](LICENSES/GPL-3.0-or-later.txt) and
[`SUPPLEMENTAL-TERMS.txt`](SUPPLEMENTAL-TERMS.txt)) and with an additional permission for
distribution through Google Play, see [`LICENSE.STORE-EXCEPTION.md`](LICENSE.STORE-EXCEPTION.md).
Documentation is licensed under the same terms.

The additional terms require the app's legal notices (the GPL's "Appropriate
Legal Notices") to keep the attribution "Stud.App by Bodo Steffen" and the
license notice, also in modified or embedded versions; wording, place and
design are free. Modified versions must be marked as such. Stud.App shows the
notices in **Settings › About**: author and copyright, the license with its
additional terms, the right to convey, the absence of warranty and the bundled
license texts.

Third-party components and their licenses: [`THIRD-PARTY-NOTICES`](THIRD-PARTY-NOTICES).
Contributions: see [`CONTRIBUTING.md`](CONTRIBUTING.md). Security reports: see
[`SECURITY.md`](SECURITY.md).

### Author

Developed by **Bodo Steffen**. Source code:
<https://github.com/sys-cr/studapp-android>
