# Mitmachen

**Deutsch** · [English](#english)

Danke für dein Interesse an Stud.App.

## Einstieg

Werkzeuge, Versionen und den ersten Build beschreibt
[`docs/install/README.md`](docs/install/README.md), Architektur und
Modulregeln [`docs/dev/README.md`](docs/dev/README.md). Zum Anmelden
brauchst du eine Stud.IP-Instanz (6.0 oder neuer) mit aktiviertem Plugin
`app-connect`.

## Ablauf

1. Lege ein Issue an, das die Änderung beschreibt.
2. Zweig von `main` ab (`feature/<kurzname>`, `fix/<kurzname>`).
3. Tests und Dokumentation gehören in denselben Pull Request.
4. Alle Pflichtprüfungen müssen grün sein (siehe unten).
5. Bitte um ein Review. Nach `main` kommt nur, was durch einen Pull Request geht.

Commit-Nachrichten folgen den
[Conventional Commits](https://www.conventionalcommits.org/) (`feat`, `fix`,
`docs`, `refactor`, `test`, `chore`, `perf`). Was Anwenderinnen und Anwender
sehen, kommt oben in [`CHANGELOG.md`](CHANGELOG.md) unter die nächste Version; fehlt der
Abschnitt, lege ihn als „Unveröffentlicht“ an. Was sich in der App ausprobieren lässt,
bekommt einen Fall in [`TESTCASES.md`](TESTCASES.md#pflege), und beide Einträge
verweisen aufeinander.

## Pflichtprüfungen

Lass sie lokal laufen, bevor du einen Pull Request aufmachst; CI prüft dasselbe:

```bash
./gradlew ktlintCheck detekt          # Formatierung und statische Analyse
./gradlew testDebugUnitTest           # Unit-Tests
./gradlew :app:verifyRoborazziDebug   # Snapshot-Tests
./gradlew :app:lintDebug              # Android Lint
./gradlew koverVerifyDebug            # Mindestabdeckung je Modul
./gradlew :app:bundleRelease lintRelease   # Release-Build, unsigniert
```

- `ktlintFormat` behebt die meisten Formatierungsfunde von selbst.
- Neues Verhalten kommt mit Tests; kritische Pfade (Anmeldung,
  JSON:API-Decoding, Sync) werden zuerst mit Test geschrieben.
- Wer die Oberfläche absichtlich ändert, nimmt die Snapshots mit
  `./gradlew :app:recordRoborazziDebug` neu auf und legt die Bilder dazu.
- Jede Kotlin-Quelle (`.kt`, `.kts`) beginnt mit dem Lizenz-Kopf (in Shell-,
  Properties- und YAML-Dateien mit `#` statt `//`):
  ```
  // SPDX-License-Identifier: GPL-3.0-or-later
  // SPDX-FileCopyrightText: 2026 Bodo Steffen
  // Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt
  ```
  `./scripts/check.sh --guards` prüft das.
- Die rechtlichen Hinweise unter Einstellungen › Über behalten nach den
  Zusatzbedingungen in `SUPPLEMENTAL-TERMS.txt` die Nennung „Stud.App von Bodo
  Steffen“ und den Lizenzhinweis; ein Beitrag darf sie umformulieren und
  verschieben, solange die Nennung zutrifft. Die Werte stehen in
  `AppAttribution` (`:core`).
- Texte der Oberfläche stehen in String-Ressourcen, deutsch und englisch.
- Kommentare sind englisch und beschreiben das Verhalten, wie es ist.

## Was eine Hochschulseite liefert

Alles Standortspezifische kommt aus der `app-connect`-Antwort der Hochschule.
Die App behandelt diese Werte als Eingabe, nicht als Wahrheit. Zwei Regeln
tragen das und gelten für jede neue Stelle:

- **Adressen.** Jede Adresse aus einer Server-Antwort, die geöffnet oder an
  eine andere App weitergegeben wird, geht durch
  `ExternalLinkSanitizer.isSafe` und muss den Host nennen, mit dem die App
  verbunden ist. Eine Adresse von einem anderen Host wird verworfen; wo es
  einen eigenen Weg gibt (etwa die aus Basis und Schlüssel gebaute
  Kalenderadresse), tritt der an ihre Stelle. Siehe `WebLoginTicketClient` und
  `CalendarSubscribeViewModel`.
- **Routen.** Eine Route, die die Discovery nennt, ist ein relativer Pfad in
  Kleinbuchstaben und sonst nichts: `DiscoveryParser.ROUTE` lässt weder Punkt
  noch Doppelpunkt noch Schema, Abfrage oder `..` zu. Daran hängt die ganze
  Absicherung gegen eine Pfadinjektion, denn aus der Route baut die App eine
  URL unter der JSON:API-Basis. Wer die Regex lockert, öffnet einen Weg aus
  dieser Basis heraus. Der Wächter dazu ist der Test „a route that is not a
  plain relative path is dropped, for every feature“ in `DiscoveryParserTest`.

## Developer Certificate of Origin

Jeder Commit wird signiert (`git commit -s`). Mit der Signatur bestätigst du das
[Developer Certificate of Origin 1.1](https://developercertificate.org). Eine
CLA gibt es nicht.

## Lizenz der Beiträge

Beiträge werden unter GPL-3.0-or-later mit den Zusatzbedingungen nach Abschnitt 7
in [`SUPPLEMENTAL-TERMS.txt`](SUPPLEMENTAL-TERMS.txt) und der zusätzlichen Erlaubnis
für den Store-Vertrieb in [`LICENSE.STORE-EXCEPTION.md`](LICENSE.STORE-EXCEPTION.md)
angenommen. Die Dokumentation steht unter denselben Bedingungen. Beiträge unter
inkompatiblen Lizenzen können nicht angenommen werden. Die rechtlichen Hinweise
unter **Einstellungen › Über** behalten die Nennung „Stud.App von Bodo Steffen“ und
den Lizenzhinweis; ein Beitrag darf sie umformulieren und verschieben, solange
die Nennung zutrifft.

## Sicherheit

Schwachstellen bitte vertraulich melden, wie in [`SECURITY.md`](SECURITY.md)
beschrieben, nicht in öffentlichen Issues.

## English

Thanks for your interest in Stud.App.

### Getting started

See [`docs/install/README.md#english`](docs/install/README.md#english) for tools, versions
and the first build, and [`docs/dev/README.md#english`](docs/dev/README.md#english)
for the architecture and module rules. Signing in needs a Stud.IP instance
(6.0 or later) with the `app-connect` plugin enabled.

### Workflow

1. Open an issue describing the change.
2. Create a branch from `main` (`feature/<short-name>`, `fix/<short-name>`).
3. Add tests and documentation in the same pull request.
4. Make sure all required checks pass (see below).
5. Request a review. Merges to `main` go through pull requests only.

Commit messages follow [Conventional Commits](https://www.conventionalcommits.org/)
(`feat`, `fix`, `docs`, `refactor`, `test`, `chore`, `perf`). User-visible
changes are added at the top of [`CHANGELOG.md`](CHANGELOG.md) under the next
version; if the section is missing, add it as "Unreleased". What people can try in the
app gets a case in [`TESTCASES.md`](TESTCASES.md#maintaining), and both entries point
to each other.

### Required checks

Run these locally before you open a pull request; CI runs the same checks:

```bash
./gradlew ktlintCheck detekt          # formatting and static analysis
./gradlew testDebugUnitTest           # unit tests
./gradlew :app:verifyRoborazziDebug   # snapshot tests
./gradlew :app:lintDebug              # Android lint
./gradlew koverVerifyDebug            # minimum coverage per module
./gradlew :app:bundleRelease lintRelease   # release build, unsigned
```

- `ktlintFormat` fixes most formatting findings automatically.
- New behaviour ships with tests; critical paths (sign-in, JSON:API decoding,
  sync) are written test-first.
- If you change the UI on purpose, re-record the snapshots with
  `./gradlew :app:recordRoborazziDebug` and commit the updated images.
- Every Kotlin source (`.kt`, `.kts`) starts with the license header (`#`
  instead of `//` in shell, properties and YAML files that carry one):
  ```
  // SPDX-License-Identifier: GPL-3.0-or-later
  // SPDX-FileCopyrightText: 2026 Bodo Steffen
  // Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt
  ```
  `./scripts/check.sh --guards` checks it.
- Under the additional terms in `SUPPLEMENTAL-TERMS.txt`, the legal notices in
  Settings › About keep the attribution "Stud.App by Bodo Steffen" and the
  license notice; a contribution may reword and move them as long as the
  attribution stays accurate. The values live in `AppAttribution` (`:core`).
- User-facing text lives in string resources, in German and English.
- Comments are in English and describe the current behaviour.

### What a university's site supplies

Everything site-specific arrives in the university's `app-connect` answer. The
app treats those values as input, not as truth. Two rules carry that, and they
hold for every new place:

- **Addresses.** Every address from a server answer that is opened or handed to
  another app goes through `ExternalLinkSanitizer.isSafe` and has to name the
  host the app is signed in to. An address on another host is dropped; where
  the app has a way of its own (the calendar address it builds from the base
  and the key, for instance), that takes its place. See `WebLoginTicketClient`
  and `CalendarSubscribeViewModel`.
- **Routes.** A route the discovery names is a relative path in lower case and
  nothing else: `DiscoveryParser.ROUTE` allows no dot, no colon, no scheme, no
  query and no `..`. The whole defence against a path injection rests on it,
  because the app builds a URL below the JSON:API base from that route.
  Loosening the regex opens a way out of that base. Its guard is the test "a
  route that is not a plain relative path is dropped, for every feature" in
  `DiscoveryParserTest`.

### Developer Certificate of Origin

Every commit must be signed off (`git commit -s`). By signing off you certify
the [Developer Certificate of Origin 1.1](https://developercertificate.org).
There is no CLA.

### License of contributions

Contributions are accepted under GPL-3.0-or-later with the additional terms
under section 7 in [`SUPPLEMENTAL-TERMS.txt`](SUPPLEMENTAL-TERMS.txt) and the additional
permission for store distribution in [`LICENSE.STORE-EXCEPTION.md`](LICENSE.STORE-EXCEPTION.md).
Documentation is licensed under the same terms. Contributions under
incompatible licenses cannot be accepted. The legal notices in **Settings › About**
keep the attribution "Stud.App by Bodo Steffen" and the license notice; a
contribution may reword and move them as long as the attribution stays
accurate.

### Security

Please report vulnerabilities privately as described in [`SECURITY.md`](SECURITY.md),
not in public issues.
