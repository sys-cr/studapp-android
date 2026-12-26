# Entwickler-Handbuch: Stud.App Android

**Deutsch** · [English](#english)

Stud.App ist ein kostenloser, quelloffener Android-Client für die Lernplattform
[Stud.IP](https://www.studip.de) (Stud.IP 6.0 oder neuer, getestet gegen 6.2).
Kotlin, Jetpack Compose, Gradle-Multi-Modul. Dieses Handbuch beschreibt die
Architektur, den Modul-Schnitt und die täglichen Befehle. Der Beitragsprozess
steht in [`CONTRIBUTING.md`](../../CONTRIBUTING.md).

Die App spricht mit der Stud.IP-Instanz der jeweiligen Hochschule und, sofern der
Standort eine Mensa konfiguriert, für den Speiseplan mit OpenMensa. Stud.IP erreicht
sie über die **JSON:API** mit **OAuth 2.0 (Authorization Code + PKCE, S256)**. Alles
Standortspezifische (OAuth-Client, Endpunkte, Branding, Links und die verfügbaren Funktionen) liefert das Stud.IP-Plugin **`app-connect`** über
seine Discovery-Route `GET /jsonapi.php/v1/app-connect/discovery`. Es gibt keinen
zentralen Server, kein Konto, kein Tracking und keine In-App-Käufe. Nutzdaten
bleiben auf dem Gerät (Room, verschlüsselter Token-Speicher).

---

## Architektur-Überblick

Die Schichtordnung kennt **keine Zyklen**; eine eingerückte Schicht wird von der darüber benutzt:

```
App / Feature  (Compose-Einstieg, Navigation, Screens, Dependency Injection)
      └── UI         (Komponenten, Theme, Design-Tokens)
            └── Domain (:core: Domain-Typen, Feature-Schlüssel, Rollen,
                        Repository-Verträge)

App            (setzt die Data-Schicht hinter die Verträge)
      └── Data       (:data:*: Netzwerk, JSON:API-Client, Auth, Persistenz,
                      Sync, Mensa; erfüllt die Verträge)
            ├── Domain (:core)
            └── Infrastruktur (Ktor/OkHttp, Room, AppAuth,
                               Keystore-versiegelte Preferences, WorkManager)
```

`:core` hängt von keinem anderen Modul ab.

Die Modul-Isolation wird **zur Compile-Zeit erzwungen**: Ein Feature-Modul kann
kein anderes Feature-Modul importieren, weil die Gradle-Abhängigkeit fehlt.

### Gradle-Module

| Modul | Verantwortung |
|---|---|
| `:app` | Compose-Einstieg (`MainActivity`, `StudApp2Application`), Fünf-Tab-Shell, Navigation, Overlays (Einstellungen, Profil, Ankündigungen), Koin-Module (`di/AppModule.kt`), Hintergrund-Aktualisierung und lokale Benachrichtigungen (WorkManager), Homescreen-Widget, Documents-Provider. |
| `:ui` | Compose-Komponenten, Material-3-Theme und Design-Tokens (`DesignTokens.kt`: Abstände, Radien, Farben, Typografie). |
| `:core` | Domain-Typen (z. B. `Organization`), Feature-Schlüssel, Rollenauflösung, Repository-Verträge. Kennt **keine** Persistenz- oder Plattform-Details. |
| `:data:net` | Gehärteter HTTP-Client: nur HTTPS, TLS 1.3 bevorzugt, TLS 1.2 Mindestversion. |
| `:data:jsonapi` | JSON:API-Client (`JsonApiClient`), Ressourcen-Decoding, ETag-Behandlung, Standort-Discovery (`DiscoveryClient`), Geräteregistrierung, Aktivitäts-Stream. |
| `:data:auth` | `AuthService` (AppAuth-Android, OAuth 2.0 + PKCE), Token-Speicher (Werte AES-GCM-versiegelt mit Keystore-Schlüssel; alte EncryptedSharedPreferences-Dateien werden einmalig migriert), Sitzungs- und App-Einstellungen. |
| `:data:persistence` | Room-Datenbank, DAOs, Entities, Repository-Implementierungen. |
| `:data:sync` | Sync-Koordination, einschließlich der Blubber-Sync-Engine. |
| `:data:mensa` | Mensaplan aus OpenMensa, sofern der Standort eine Mensa konfiguriert. |
| `:data:testing` | Gemeinsames Testmaterial (scheiternder Server, Fakes); nur für Tests. |
| `:feature:login` | Verbinden-Bildschirm: QR-Scan, Adresseingabe, Bestätigung des Standorts, Kopplung und OAuth-Anmeldung. |
| `:feature:courses` | Veranstaltungsliste, Detailseite, Werkzeuge für Lehrende. |
| `:feature:files` | Dateibrowser, Download und Upload, Dokumentenscanner mit Texterkennung. |
| `:feature:events` | Terminliste und Stundenplan. |
| `:feature:messages` | Postfach, Nachrichtendetail und Editor. |
| `:feature:announcements` | Ankündigungsliste und Detail. |
| `:feature:blubber` | Chat: Unterhaltungen, Kanal, neuer Direktchat, Teilnehmende. |
| `:feature:catalogue` | Vorlesungsverzeichnis: Baum und Suche. |
| `:feature:settings` | Einstellungen, Datenschutz-Kurzfassung, Barrierearm-Modus. |
| `:feature:courseware` | Courseware einer Veranstaltung, nur lesend: Lerneinheiten, Seitenbaum, Seiten mit ihren Blöcken (wenn der Standort `courseware` meldet). |
| `:feature:forum` | Forum einer Veranstaltung: Diskussionsliste, Diskussion mit Antwort, Zitat und Reaktionen; Rückfall auf das Web-Forum. |
| `:baselineprofile` | Erzeugung des Baseline-Profils. |

Jedes Modul trägt ein eigenes `README.md` mit derselben Verantwortung in Kurzform,
seinen Abhängigkeiten und dem Befehl, der es testet.

### Modul-Regeln

- Feature-Module importieren **nie** andere Feature-Module (Compile-Zeit-erzwungen).
- `:ui` importiert **nur** `:core`.
- `:core` kennt **keine** Persistenz-Details (Room liegt in `:data:persistence`).
- **Koin wird nur in `:app` verwendet.** Alle anderen Module nutzen einfache
  Konstruktor-Injektion und kennen den DI-Container nicht.

### Standorte und Discovery

Jeder Standort ist ein `Organization`-Datensatz: Host, JSON:API-Basis-URL,
OAuth-Endpunkte und Client-ID, Branding, Links und die Menge der
Feature-Schlüssel. Die App bezieht diesen Datensatz über die Discovery-Route von
`app-connect` (`DiscoveryClient` in `:data:jsonapi`: nur https, derselbe Ursprung
für alle Endpunkte, keine Weiterleitungen, Größen- und Zeitlimit,
`If-None-Match`) und hält den bestätigten Standort als Snapshot in der
Room-Tabelle `organization`. Schlüssel ist die Standort-ID aus Host, Port und
Basispfad (`SiteIds` in `:core`): `studip.example.org`, `localhost:8032` oder
`example.org/studip`. Ist Stud.IP unter einem Pfad installiert, beginnt jede
Adresse der App mit `https://<host><Basispfad>`, die Discovery liegt unter
`<Basispfad>/jsonapi.php/v1/app-connect/discovery`, und alle Endpunkte der
Discovery müssen unterhalb des Basispfads liegen; Punktsegmente, kodierte
Trennzeichen (`%2F`, `%5C`), ein kodiertes Prozentzeichen und `;` sind dort nicht
erlaubt. Für die Wurzel eines Hosts
bleibt die ID der Host, bestehende Standorte behalten so ihre Kennung. Die
Regeln für Host, Basispfad und Kopplungscode legt der Vertrag
[`contract/connect-link.md`](https://github.com/sys-cr/app-connect/blob/main/contract/connect-link.md) im Repository `app-connect` fest; seine Testvektoren
liegen als Kopie unter `core/src/test/resources/contract/`. Die App enthält
keine Liste von Standorten. Verbunden wird über den QR-Code aus dem Profil oder einen
Connect-Link (`ConnectLinkParser` in `:core`) mit Kopplungscode oder über die
Adresse mit Anmeldung im Browser und anschließender Geräteregistrierung. Alle
Standorte nutzen dieselbe Redirect-URI `de.studapp2.open:/oauth2/callback`;
Tokens werden nur am Token-Endpunkt aus der Discovery getauscht und erneuert.
Der Snapshot nennt die App-Version, die ihn geschrieben hat; stammt er von einer
anderen, fragt `RoomOrganizationRepository` einmal ohne ETag, damit neue Felder der
Discovery nicht hinter einem 304 verborgen bleiben.

**Hinweis der Hochschule.** `DisclaimerGate` (`:core`) zeigt `instance.disclaimer`, solange
dessen Version für den Standort nicht bestätigt ist. Nennt die Token-Antwort der Kopplung
in `app_connect_disclaimer` die in Stud.IP bestätigte Version, speichert `ConnectViewModel`
sie beim Start der Sitzung wie eine eigene Bestätigung; andere Grants liefern sie nicht.

**Ende einer Sitzung durch den Server.** `AuthService` unterscheidet an der Antwort
des Token-Endpunkts: Nennt sie im Feld `app_connect_code` einen Wert von
`AccessRefusal` (`:core`), ist das Konto gesperrt oder ausgeschlossen; ein totes
Refresh-Token ohne dieses Feld heißt „Gerät entfernt“. Dieselben Codes in einem 403
der JSON:API wirken ebenso. Jede Anfrage trägt intern den Stempel der Sitzung, unter
der sie gesendet wurde; eine verspätete Ablehnung einer früheren Sitzung bleibt
folgenlos. Beim Verbinden zeigt `ConnectViewModel` den Grund und kehrt zur Adresse
zurück. `TeardownRunner` nennt der Person den genauesten Grund, wenn mehrere
zusammentreffen. „Alle lokalen Daten löschen“ entfernt auch die bestätigten
Hinweisversionen (`disclaimer_confirmed_<Standort>`), das Abmelden behält sie.

Die Sichtbarkeit von Funktionen folgt `Organization.features` (Feature-Registry
von `app-connect`). Die Registry steuert nur die Anzeige; über den Zugriff
entscheidet die Stud.IP-Instanz.

Aus `branding.accentColor` der Discovery wird das Farbschema des Standorts
(`StudAppColorScheme.location` in `:ui`, nach denselben Kontrastregeln wie die
eingebauten Schemata). Die Wahl der Person ist eine Geräte-Einstellung in den
App-Einstellungen und bleibt nach dem Abmelden; das Schema des Standorts geht
mit dem Snapshot.

**Orte von Terminen.** Meldet die Discovery das Feature `eventPlaces` als
`{"version": 1, "route": "app-connect/course-dates/places"}`, wird die Route
(relativ zur JSON:API-Basis, geprüft als schlichter Pfad in Kleinbuchstaben) als
`Organization.eventPlacesRoute` gehalten. `EventPlacesClient` fragt
`GET <route>?filter[ids]=a,b` mit höchstens 50 IDs je Anfrage; die Antwort ist
schlichtes JSON,
`{"data":[{"dateId":…,"places":[{"name":…,"coordinates":{"lat":…,"lon":…},"link":"https://…"}]}]}`,
`coordinates` und `link` sind optional, IDs ohne Zugriff fehlen einfach.
`EventPlace.of` verwirft Links ohne https und Koordinaten außerhalb des Bereichs.
Nur die nächste Sitzung auf der Veranstaltungsseite und die Termin-Ansicht fragen
(nie Listenzeilen), gespeichert wird nichts, und ohne Feature, bei 404 oder
jedem Fehler bleibt der Freitext-Raum. Der Karten-Eintrag öffnet erst beim
Tippen einen `geo:`-Link.

### Compose-Einstieg

`StudApp2Application` ist die `Application`-Klasse und startet Koin;
`MainActivity` hält den Compose-Baum. Ein Root-ViewModel entscheidet zwischen der
Anmeldung (Standort-Auswahl + OAuth über den System-Browser) und der
angemeldeten `MainShell`. Die Shell hat fünf Tabs (Aktuelles, Termine, Dateien,
Nachrichten, Veranstaltungen) mit Einstellungen (Profilkarte, die Seiten
Erscheinungsbild, Mitteilungen & Aktualisierung, Privatsphäre und App-Sprache,
Schnellzugriff) und Ankündigungen als Overlays. Veranstaltungsfarben sind die
Stud.IP-Farbgruppen 0–8 in der Room-Tabelle `courses` (`colorGroup`,
`colorChosen` für eine Wahl in der App, die spätere Syncs behalten); den Ton
liefert das aktive Schema.

### JSON:API-Client

`JsonApiClient` (in `:data:jsonapi`) sendet `Accept: application/vnd.api+json`
und bei Schreibzugriffen `Content-Type: application/vnd.api+json`. Er dekodiert
typisierte `JsonApiResource`-Werte, folgt der Paginierung, nutzt Delta-Sync
(`filter[updated_since]`), wo der Server ihn unterstützt, und validiert mit ETag /
`If-None-Match`. Bietet eine Stud.IP-Instanz eine Ressource nicht an, blendet die
Oberfläche sie aus, statt zu scheitern.

**Fehlerhinweis.** Jede Antwort außerhalb von 2xx läuft durch eine Stelle, auch bei
Methoden, die nur `null` oder `false` zurückgeben. `AppConnectErrors.reportableProblem`
entscheidet, ob sie meldenswert ist (5xx außer 502 bis 504 ohne Plugin-Code, 4xx mit
einem unerwarteten Plugin-Code); `ServerProblemReporter` in `:app` zeigt höchstens
einen Hinweis und denselben Status und Code nur alle 15 Minuten. Wer einen Fehler
selbst auffängt, führt seine Anfragen in `holdingProblemNotices` aus (gemeldet wird
erst das endgültige Scheitern); Hintergrundarbeit läuft in `withoutProblemNotices`.

**Forum.** `ForumSyncService` (`:data:sync`) liest `GET /courses/{id}/forum-discussions`
und `GET /forum-discussions/{id}/postings` (ab Stud.IP 6.1) nach Room. Für
nicht öffentliche Kurse antwortet Stud.IP dort mit `403`; ältere Versionen kennen sie nicht (`404`). Beides führt auf das Web-Forum, auch wenn
noch Daten gespeichert sind, und löscht das Gespeicherte. Vor 6.1 öffnet die Kachel
gleich die Webseite. Die
Web-Adresse baut `ForumWebLink` aus `Organization.studipVersion`: ab 6.1
`course/forum/topics`, davor `course/forum/index`. Autoren fragt die App nur zu Beiträgen
ab. Die Relation `user` einer Diskussion bleibt ungenutzt: Sie nennt den Eröffner auch bei
anonymem Eröffnungsbeitrag. Er kommt deshalb aus dem gelesenen Eröffnungsbeitrag und fehlt,
wenn dieser anonym ist. Von anonymen Beiträgen wird kein Name gespeichert. Bricht die Verbindung nach dem Absenden ab, prüft der Dienst
vor einem erneuten Absenden, ob der Beitrag schon da ist.

### Hintergrund-Aktualisierung und Benachrichtigungen

Die App nutzt WorkManager für eine periodische Hintergrund-Aktualisierung und
zeigt **lokale Benachrichtigungen** für Neues in den Veranstaltungen und für einen
erhaltenen Platz (`app/.../news`).

Erinnerungen vor Terminen (`app/.../reminders`) sind ebenfalls lokal:
`SessionReminderSync` folgt den gespeicherten Terminen und dem Schalter, plant
mit `SessionReminderPlan` (`:core`; nächste zwei Wochen, höchstens 60, nie
ausgefallene Termine) und reiht je Termin einen verzögerten WorkManager-Job ein.
Die Job-Daten enthalten nur Termin-ID und Beginn; `SessionReminderWorker` liest
Titel und Raum beim Auslösen aus Room und zeigt eine private Mitteilung, deren
Sperrbildschirm-Fassung keine Veranstaltung nennt. Der Planer ist Sitzungsarbeit,
der Teardown zieht den Plan zurück.

Ein Diagramm liegt unter [`assets/architektur-de.svg`](assets/architektur-de.svg).

---

## Voraussetzungen

- **JDK 21** (für den Gradle-Daemon festgelegt in
  `gradle/gradle-daemon-jvm.properties`) und **Android Studio** (oder die
  Android-SDK-Kommandozeilen-Tools).
- **Android SDK** mit `compileSdk` 37.1 und `targetSdk` 36; Mindestversion Android 13
  (API 33).
- Ein Emulator oder physisches Gerät für instrumentierte Tests.
- Zum Anmelden: eine Stud.IP-Instanz (6.0 oder neuer) mit aktiviertem
  `app-connect`, am besten 1.3.1 oder neuer (für das Forum nötig).

Die vollständige Anleitung zum Bauen aus dem Quellcode steht in
[`../install/README.md`](../install/README.md).

---

## Tägliche Befehle

```bash
./gradlew :app:assembleDebug          # Debug-APK bauen
./gradlew :app:installDebug           # auf laufendem Emulator/Gerät installieren
./gradlew testDebugUnitTest           # Unit-Tests
./gradlew :app:verifyRoborazziDebug   # Snapshot-Tests (Roborazzi)
./gradlew :app:recordRoborazziDebug   # Snapshots nach gewollten UI-Änderungen neu aufnehmen
./gradlew detekt ktlintCheck          # statische Analyse; ktlintFormat korrigiert automatisch
./gradlew :app:lintDebug              # Android Lint
./gradlew :app:connectedDebugAndroidTest  # instrumentierte Tests (Emulator/Gerät)
./gradlew koverHtmlReportDebug        # Abdeckungsbericht je Modul (build/reports/kover/)
./gradlew koverVerifyDebug            # Abdeckungs-Ratsche (auch Teil von `check`)
./scripts/check.sh                    # diese Prüfungen auf einmal, wie sie eine Änderung bestehen muss
```

Dieselben Prüfungen laufen in der CI (`.github/workflows/ci.yml`), zusammen mit
dem Release-Build (`:app:bundleRelease lintRelease`), der DCO-Prüfung und dem Secret-Scan. Instrumentierte Tests
laufen nicht in der CI, sondern auf einem Emulator oder Gerät.

### Abdeckungs-Schwelle

Die Schwelle ist eine Ratsche: Sie hält den Stand, der beim Einführen gemessen
wurde, und schlägt fehl, sobald eine Änderung darunter fällt. Verbessert sich
ein Modul, wird die Zahl angehoben; gesenkt wird sie nie, damit eine Änderung
durchgeht.

- **Abdeckung** (Kover, Debug-Unit-Tests): Mindestabdeckung der Zeilen und
  Zweige je Modul in `config/quality/coverage-baseline.properties`, geprüft von
  `koverVerifyDebug`. Ziele (Zweigabdeckung): 90 % für
  `:core` und `:data:*`, 85 % für `:ui` und `:feature:*`, 75 % für `:app`.

---

## Werkzeuge

| Werkzeug | Zweck | Deklariert in |
|---|---|---|
| Gradle (Wrapper) | Build-System | `gradlew`, `gradle/` |
| Kotlin, KSP | Sprache, Annotation-Processing | `gradle/libs.versions.toml` |
| Jetpack Compose | UI-Toolkit | Compose BOM |
| Koin | Dependency Injection (nur `:app`) | Version-Katalog |
| AppAuth-Android | OAuth 2.0 + PKCE | Version-Katalog |
| Ktor-Client | HTTP / JSON:API | Version-Katalog |
| Room | Lokale Persistenz | Version-Katalog |
| WorkManager | Hintergrund-Aktualisierung | Version-Katalog |
| ktlint, detekt | Formatierung und statische Analyse | Version-Katalog, `config/detekt/detekt.yml` |
| Roborazzi | Snapshot-Tests | Version-Katalog |
| Kover | Abdeckung je Modul, Ratsche | Version-Katalog, `config/quality/coverage-baseline.properties` |

---

## Projekt-Konventionen

- State-Holder-Muster (`ViewModel` + `StateFlow`); `Dispatchers.IO` nur in der
  Data-Schicht und dort, wo die Oberfläche selbst Dateien liest oder schreibt (Scan, Export,
  Lizenztexte, Bildspeicher).
- Material 3; Farben kommen aus dem Farbschema der App, dynamische Farben sind abgeschaltet.
- Keine fest verdrahteten sichtbaren Texte: Alle Strings liegen in
  `res/values*/strings.xml` (Deutsch und Englisch) und werden über
  `stringResource(...)` gelesen.
- Keine Secrets im Git: Tokens liegen AES-GCM-versiegelt in Preferences
  (Schlüssel im Android-Keystore); Signaturmaterial bleibt in CI-Secrets oder einer nicht
  getrackten `keystore.properties`.
- Jede Kotlin-Quelldatei beginnt mit `SPDX-License-Identifier: GPL-3.0-or-later`,
  der Copyright-Zeile und direkt darunter
  `Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt`
  (geprüft von `./scripts/check.sh --guards`).
- Autor, Copyright-Jahr und Lizenz stehen zentral in `AppAttribution`
  (`:core`) und erscheinen unter Einstellungen › Über als rechtliche Hinweise
  der App („Appropriate Legal Notices“ der GPL). Die Zusatzbedingungen
  verlangen nur, dass diese Hinweise die Nennung „Stud.App von Bodo Steffen“
  und den Lizenzhinweis behalten; Ort und Gestaltung sind frei, geänderte
  Fassungen sind als solche zu kennzeichnen. Die Lizenztexte kopiert der
  Build (`:feature:settings`, Task `copyLicenseTexts`) aus dem Repo-Root in die
  Assets.
- Kommentare sind englisch und beschreiben das aktuelle Verhalten.
- Barrierefreiheit (WCAG 2.2 AA) und TLS 1.2 als Mindestversion (TLS 1.3
  bevorzugt) sind harte Anforderungen.

## Git LFS

Die Referenzbilder der Snapshot-Tests liegen in Git LFS:
`git lfs install && git lfs pull`.

## Abhängigkeiten prüfen

`gradle/verification-metadata.xml` hält die SHA-256-Prüfsummen aller
aufgelösten Artefakte; Gradle bricht bei einer abweichenden oder unbekannten
Datei ab. Nach jeder neuen oder geänderten Abhängigkeit (auch Dependabot-PRs)
die Datei neu schreiben und den Diff prüfen:

```bash
./gradlew --write-verification-metadata sha256 :app:assembleDebug testDebugUnitTest \
  detekt ktlintCheck :app:lintDebug :app:bundleRelease
```

Der Befehl erfasst nur Dateien des eigenen Betriebssystems. Von `aapt2` gibt es
je eine für Linux, macOS und Windows: Nach einem Wechsel des Android-Gradle-Plugins
die beiden fehlenden Einträge von Hand ergänzen. Die Prüfsummen stehen in Googles
Maven-Repository neben den Dateien (`.jar.sha256`).

Alle Abhängigkeiten kommen von Maven Central oder aus Googles Maven-Repository.
Einzige Ausnahme ist Tesseract4Android, die Texterkennung des Dokumentenscanners:
sie wird nur auf JitPack veröffentlicht. Das Repository in `settings.gradle.kts`
ist deshalb auf genau dieses eine Modul eingegrenzt, und die Prüfsummen oben
binden die Dateien fest. JitPack baut auf Abruf; die gebaute Datei steht damit
trotzdem fest.

Dependabot (`.github/dependabot.yml`) schlägt wöchentlich Updates für den
Version-Catalog und die (per Commit-SHA gepinnten) GitHub Actions vor.

Siehe auch: [`../install/README.md`](../install/README.md) (Bauen aus
dem Quellcode), [`../admin/README.md`](../admin/README.md) (Hinweise
für Betreiber).

## English

Stud.App is a free, open-source Android client for the
[Stud.IP](https://www.studip.de) learning platform (Stud.IP 6.0 or later, tested
against 6.2). Kotlin, Jetpack Compose, Gradle multi-module. This guide covers
the architecture, the module layout and the day-to-day commands. The
contribution process is described in [`CONTRIBUTING.md`](../../CONTRIBUTING.md).

The app talks to the Stud.IP instance of each university and, where the site configures a
canteen, to OpenMensa for the menu. It reaches Stud.IP through the
**JSON:API** over **OAuth 2.0 (authorization code + PKCE, S256)**. Everything
site-specific (OAuth client, endpoints, branding, links and the set of
available features) comes from the Stud.IP plugin **`app-connect`** through its
discovery route `GET /jsonapi.php/v1/app-connect/discovery`. There is no central
server, no account, no tracking and no in-app purchase. User data stays on the
device (Room, encrypted token storage).

---

### Architecture overview

The layering has **no cycles**; the layer above uses the one indented below it:

```
App / Feature  (Compose entry, navigation, screens, dependency injection)
      └── UI         (components, theme, design tokens)
            └── Domain (:core: domain types, feature keys, role resolution,
                        repository contracts)

App            (puts the data layer behind the contracts)
      └── Data       (:data:*: network, JSON:API client, auth, persistence,
                      sync, canteen; fulfils the contracts)
            ├── Domain (:core)
            └── Infrastructure (Ktor/OkHttp, Room, AppAuth,
                                Keystore-sealed preferences, WorkManager)
```

`:core` depends on no other module.

Module isolation is **enforced at compile time**: a feature module cannot import
another feature module because the Gradle dependency does not exist.

#### Gradle modules

| Module | Responsibility |
|---|---|
| `:app` | Compose entry (`MainActivity`, `StudApp2Application`), the five-tab shell, navigation, overlays (settings, profile, announcements), Koin modules (`di/AppModule.kt`), background refresh and local notifications (WorkManager), home-screen widget, document provider. |
| `:ui` | Compose components, the Material 3 theme and the design tokens (`DesignTokens.kt`: spacing, radius, colours, typography). |
| `:core` | Domain types (e.g. `Organization`), feature keys, role resolution, repository contracts. Knows **no** persistence or platform detail. |
| `:data:net` | Hardened HTTP client: HTTPS only, TLS 1.3 preferred, TLS 1.2 minimum. |
| `:data:jsonapi` | JSON:API client (`JsonApiClient`), resource decoding, ETag handling, site discovery (`DiscoveryClient`), device registration, activity stream. |
| `:data:auth` | `AuthService` (AppAuth-Android, OAuth 2.0 + PKCE), token storage (values sealed with AES-GCM under a Keystore key; old EncryptedSharedPreferences files are migrated once), session and app preferences. |
| `:data:persistence` | Room database, DAOs, entities, repository implementations. |
| `:data:sync` | Sync coordination, including the Blubber sync engine. |
| `:data:mensa` | Canteen menu from OpenMensa, if the site configures a canteen. |
| `:data:testing` | Shared test material (failing server, fakes); for tests only. |
| `:feature:login` | Connect screen: QR scan, address entry, site confirmation, pairing and the OAuth sign-in flow. |
| `:feature:courses` | Course list, course detail, lecturer tools. |
| `:feature:files` | File browser, download and upload, document scanner with text recognition. |
| `:feature:events` | Event list and timetable. |
| `:feature:messages` | Inbox, message detail and composer. |
| `:feature:announcements` | Announcement list and detail. |
| `:feature:blubber` | Chat: conversation list, channel, new direct chat, participants. |
| `:feature:catalogue` | Course-catalogue browse tree and search. |
| `:feature:settings` | Settings, privacy summary, accessibility mode. |
| `:feature:courseware` | Courseware of a course, read only: units, page tree, pages with their blocks (when the site reports `courseware`). |
| `:feature:forum` | A course's forum: thread list, thread with replies, quotations and reactions; falls back to the web forum. |
| `:baselineprofile` | Baseline-profile generation. |

Each module carries a `README.md` of its own with the same responsibility in short,
its dependencies and the command that tests it.

#### Module rules

- Feature modules **never** import other feature modules (compile-time enforced).
- `:ui` imports **only** `:core`.
- `:core` knows **no** persistence detail (Room lives in `:data:persistence`).
- **Koin is used only in `:app`.** All other modules use plain constructor
  injection and know nothing about the DI container.

#### Sites and discovery

Each site is an `Organization` record: host, JSON:API base URL, OAuth endpoints
and client ID, branding, links and the set of feature keys. The app fetches this
record from the site's `app-connect` discovery route (`DiscoveryClient` in
`:data:jsonapi`: https only, same origin for every endpoint, no redirects, size
and time limits, `If-None-Match`) and keeps the confirmed site as a snapshot in
the Room table `organization`. Its key is the site id made of host, port and
base path (`SiteIds` in `:core`): `studip.example.org`, `localhost:8032` or
`example.org/studip`. When Stud.IP is installed below a path, every address the
app builds starts with `https://<host><base path>`, the discovery sits at
`<base path>/jsonapi.php/v1/app-connect/discovery`, and every endpoint of the
discovery must lie below the base path; dot segments, encoded separators (`%2F`,
`%5C`), an encoded percent sign and `;` are not allowed there. For the root of a host the id stays
the host, so existing sites keep their id. The rules for host, base path and
pairing code are set by the contract [`contract/connect-link.md`](https://github.com/sys-cr/app-connect/blob/main/contract/connect-link.md) in the
`app-connect` repository; a copy of its test vectors lives in
`core/src/test/resources/contract/`. The app contains no list of
sites. A site is connected from the profile QR code or a connect link
(`ConnectLinkParser` in `:core`) with a pairing code, or by address with a
browser sign-in followed by the device registration. All sites use the same
redirect URI `de.studapp2.open:/oauth2/callback`; tokens are only exchanged and
refreshed at the token endpoint the discovery names. The snapshot names the app
version that wrote it; if it comes from another one, `RoomOrganizationRepository`
asks once without the ETag, so new parts of the discovery do not stay hidden behind
a 304.

**Notice of the institution.** `DisclaimerGate` (`:core`) shows `instance.disclaimer` until
its version is confirmed for the site. If the token answer of the pairing names the version
confirmed in Stud.IP in `app_connect_disclaimer`, `ConnectViewModel` stores it like a
confirmation of its own when the session starts; other grants do not deliver it.

**When the server ends a session.** `AuthService` tells the cases apart by the token
endpoint's answer: if it names a value of `AccessRefusal` (`:core`) in the member
`app_connect_code`, the account is blocked or kept out; a dead refresh token without
that member means "device removed". The same codes in a 403 of the JSON:API have the
same effect. Every request internally carries the stamp of the session it was sent
under; a late refusal of an earlier session has no effect. While connecting,
`ConnectViewModel` shows the reason and returns to the address. `TeardownRunner`
tells the person the most specific reason when several come together. "Delete all
local data" also removes the confirmed notice versions (`disclaimer_confirmed_<site>`),
a sign-out keeps them.

Feature visibility follows `Organization.features` (the feature registry of
`app-connect`). The registry only controls what the app displays; access is
decided by the Stud.IP instance.

The discovery's `branding.accentColor` becomes the site's colour scheme
(`StudAppColorScheme.location` in `:ui`, derived by the same contrast rules as
the built-in schemes). The user's choice is a device setting in the app
preferences and survives sign-out; the site's scheme goes with the snapshot.

**Places of course dates.** When the discovery announces the feature
`eventPlaces` as `{"version": 1, "route": "app-connect/course-dates/places"}`,
the route (relative to the JSON:API base, checked as a plain lower-case path)
is kept as `Organization.eventPlacesRoute`. `EventPlacesClient` asks
`GET <route>?filter[ids]=a,b` with at most 50 ids per request; the answer is
plain JSON, `{"data":[{"dateId":…,"places":[{"name":…,"coordinates":{"lat":…,"lon":…},"link":"https://…"}]}]}`,
with `coordinates` and `link` optional and ids the person may not see simply
missing. `EventPlace.of` drops non-https links and coordinates out of range.
Only the course page's next session and the session detail ask (never list
rows), nothing is stored, and a missing feature, a 404 or any failure keeps
the free-text room. The map entry opens a `geo:` link on tap only.

#### Compose entry

`StudApp2Application` is the `Application` class and starts Koin; `MainActivity`
hosts the Compose tree. A root view model decides between the sign-in flow (site
picker + OAuth via the system browser) and the authenticated `MainShell`. The
shell is a five-tab layout (Latest, Schedule, Files, Messages, Courses) with
settings (profile card, the pages Appearance, Notifications & refresh, Privacy
and App language, quick access) and announcements shown as overlays. Course
colours are Stud.IP colour groups 0–8 in the Room table `courses`
(`colorGroup`, `colorChosen` for a choice made in the app, which later syncs
keep); the active scheme supplies the tone.

#### JSON:API client

`JsonApiClient` (in `:data:jsonapi`) sends
`Accept: application/vnd.api+json` and, for writes,
`Content-Type: application/vnd.api+json`. It decodes typed `JsonApiResource`
values, follows pagination, uses delta sync (`filter[updated_since]`) where the
server supports it and revalidates with ETag / `If-None-Match`. If a Stud.IP
instance does not expose a resource, the UI hides it instead of failing.

**Problem notice.** Every non-2xx answer passes one place, also for methods that only
return `null` or `false`. `AppConnectErrors.reportableProblem` decides whether it is
worth reporting (5xx except 502 to 504 without a plugin code, 4xx with an unexpected
plugin code); `ServerProblemReporter` in `:app` shows at most one notice, and the same
status and code only every 15 minutes. A caller that recovers from a failure runs its
requests in `holdingProblemNotices` (only the final failure is reported); background
work runs in `withoutProblemNotices`.

**Forum.** `ForumSyncService` (`:data:sync`) reads `GET /courses/{id}/forum-discussions`
and `GET /forum-discussions/{id}/postings` (Stud.IP 6.1 and later) into Room. For
courses that are not public Stud.IP answers `403` there; older versions do not have them (`404`). Both lead to the web forum, even with
data stored, and delete what was stored. Before 6.1 the tile opens the web page right
away. `ForumWebLink` builds the
web address from `Organization.studipVersion`: `course/forum/topics` from 6.1 on,
`course/forum/index` before. The app asks for authors with the postings only. A discussion's
`user` relationship stays unused: it names who started the thread even when the opening
posting is anonymous. That person therefore comes from the opening posting once it was read,
and is missing when it is anonymous. No name is stored for an anonymous posting. If the
connection breaks after sending, the service checks whether the posting has arrived before
it sends it again.

#### Background refresh and notifications

The app uses WorkManager for a periodic background refresh and posts **local
notifications** for news in the courses and for a place obtained (`app/.../news`).

Reminders before sessions (`app/.../reminders`) are local too:
`SessionReminderSync` follows the stored sessions and the switch, plans with
`SessionReminderPlan` (`:core`; next two weeks, at most 60, never cancelled
sessions) and enqueues one delayed WorkManager job per session. The job data
holds only the session id and start; `SessionReminderWorker` reads title and
room from Room when it fires and posts a private notification whose lock-screen
version names no course. The planner is session work, and the teardown
withdraws the plan.

A diagram lives in [`assets/architektur-en.svg`](assets/architektur-en.svg).

---

### Prerequisites

- **JDK 21** (pinned for the Gradle daemon in `gradle/gradle-daemon-jvm.properties`)
  and **Android Studio** (or the Android SDK command-line tools).
- **Android SDK** with `compileSdk` 37.1 and `targetSdk` 36; minimum supported version
  Android 13 (API 33).
- An emulator or a physical device for instrumented tests.
- For signing in: a Stud.IP instance (6.0 or later) with `app-connect` enabled,
  preferably 1.3.1 or later (needed for the forum).

See [`../install/README.md#english`](../install/README.md#english) for the full
build-from-source walkthrough.

---

### Everyday commands

```bash
./gradlew :app:assembleDebug          # build the debug APK
./gradlew :app:installDebug           # install on a running emulator/device
./gradlew testDebugUnitTest           # unit tests
./gradlew :app:verifyRoborazziDebug   # snapshot tests (Roborazzi)
./gradlew :app:recordRoborazziDebug   # re-record snapshots after intended UI changes
./gradlew detekt ktlintCheck          # static analysis; ktlintFormat to auto-fix
./gradlew :app:lintDebug              # Android lint
./gradlew :app:connectedDebugAndroidTest  # instrumented tests (emulator/device)
./gradlew koverHtmlReportDebug        # coverage report per module (build/reports/kover/)
./gradlew koverVerifyDebug            # coverage ratchet (also part of `check`)
./scripts/check.sh                    # these gates at once, as a change must pass them
```

The same checks run in CI (`.github/workflows/ci.yml`) together with the
release build (`:app:bundleRelease lintRelease`), the DCO sign-off check and the secret scan. Instrumented
tests do not run in CI but on an emulator or device.

#### Coverage gate

The gate is a ratchet: it holds the level measured when it was added and
fails when a change drops below it. Raise a number whenever a module improves;
never lower one to make a change pass.

- **Coverage** (Kover, debug unit tests): minimum line and branch coverage per
  module in `config/quality/coverage-baseline.properties`, checked by
  `koverVerifyDebug`. Targets (branch coverage): 90 % for
  `:core` and `:data:*`, 85 % for `:ui` and `:feature:*`, 75 % for `:app`.

---

### Tool stack

| Tool | Purpose | Declared in |
|---|---|---|
| Gradle (wrapper) | Build system | `gradlew`, `gradle/` |
| Kotlin, KSP | Language, annotation processing | `gradle/libs.versions.toml` |
| Jetpack Compose | UI toolkit | Compose BOM |
| Koin | Dependency injection (`:app` only) | version catalog |
| AppAuth-Android | OAuth 2.0 + PKCE | version catalog |
| Ktor client | HTTP / JSON:API | version catalog |
| Room | Local persistence | version catalog |
| WorkManager | Background refresh | version catalog |
| ktlint, detekt | Formatting and static analysis | version catalog, `config/detekt/detekt.yml` |
| Roborazzi | Snapshot tests | version catalog |
| Kover | Coverage per module, ratchet | version catalog, `config/quality/coverage-baseline.properties` |

---

### Project conventions

- State-holder pattern (`ViewModel` + `StateFlow`); `Dispatchers.IO` only in the
  data layer and where the UI itself reads or writes files (scan, export, licence texts,
  image cache).
- Material 3; colours come from the app's colour scheme, dynamic colour is switched off.
- No hard-coded user-facing strings: all strings live in `res/values*/strings.xml`
  (German and English) and are read via `stringResource(...)`.
- No secrets in git: tokens live AES-GCM-sealed in preferences (key in the Android Keystore);
  signing material stays in CI secrets or an untracked `keystore.properties`.
- Every Kotlin source starts with `SPDX-License-Identifier: GPL-3.0-or-later`,
  the copyright line and, directly below it,
  `Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt`
  (checked by `./scripts/check.sh --guards`).
- Author, copyright year and license live in `AppAttribution` (`:core`) and
  appear in Settings › About as the app's legal notices (the GPL's
  "Appropriate Legal Notices"). The additional terms only require these
  notices to keep the attribution "Stud.App by Bodo Steffen" and the license
  notice; place and design are free, and modified versions must be marked as
  such.
  The build (`:feature:settings`, task `copyLicenseTexts`) copies the license
  texts from the repository root into the assets.
- Comments are in English and describe the current behaviour.
- Accessibility (WCAG 2.2 AA) and TLS 1.2 as the minimum (TLS 1.3 preferred) are
  hard requirements.

### Git LFS

The reference images of the snapshot tests are stored with Git LFS:
`git lfs install && git lfs pull`.

### Dependency verification

`gradle/verification-metadata.xml` holds the SHA-256 checksums of every
resolved artifact; Gradle stops on a changed or unknown file. After adding or
updating a dependency (Dependabot PRs included), rewrite it and review the
diff:

```bash
./gradlew --write-verification-metadata sha256 :app:assembleDebug testDebugUnitTest \
  detekt ktlintCheck :app:lintDebug :app:bundleRelease
```

The command only records the files of your own operating system. `aapt2` comes
as one file each for Linux, macOS and Windows: after changing the Android Gradle
plugin, add the two missing entries by hand. Google's Maven repository lists the
checksums next to the files (`.jar.sha256`).

Every dependency comes from Maven Central or Google's Maven repository. The one
exception is Tesseract4Android, the text recognition of the document scanner: it
is published on JitPack only. The repository in `settings.gradle.kts` is
therefore narrowed to that single module, and the checksums above pin the files.
JitPack builds on request, which leaves the built file fixed all the same.

Dependabot (`.github/dependabot.yml`) proposes weekly updates for the version
catalog and the GitHub Actions (pinned to commit SHAs).

See also: [`../install/README.md#english`](../install/README.md#english) (build from
source), [`../admin/README.md#english`](../admin/README.md#english) (notes for
university administrators).
