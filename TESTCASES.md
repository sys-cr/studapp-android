# Testfälle Stud.App für Android

**Deutsch** · [English](#english)

Der [Changelog](CHANGELOG.md) sagt, was sich geändert hat. Diese Datei zeigt, wie du es ausprobierst und was dabei herauskommen soll. Sie richtet sich an alle, die die App nutzen, und mit eigenen Fällen an alle, die ein Stud.IP betreiben.

Springen: [Alle Fälle](#uebersicht) · [Version 1.1.0](#v1.1.0) · [Nachschlagen](#nachschlagen) · [Diese Datei pflegen](#pflege)

<a id="uebersicht"></a>

## Alle Fälle

★ genügt als Kurzprüfung nach einem Update. „Geändert“ nennt die Version, in der sich das erwartete Ergebnis zuletzt geändert hat.

| Fall | ★ | Was | Für | Seit | Geändert |
|---|---|---|---|---|---|
| [AND-001](#and-001) | ★ | Verbinden | Nutzende | [1.1.0](#v1.1.0) | |
| [AND-002](#and-002) |  | Stud.IP unter einem Unterpfad | Nutzende | [1.1.0](#v1.1.0) | |
| [AND-003](#and-003) | ★ | Abmelden | Nutzende | [1.1.0](#v1.1.0) | |
| [AND-004](#and-004) | ★ | Startseite | Nutzende | [1.1.0](#v1.1.0) | |
| [AND-005](#and-005) |  | Forum | Nutzende | [1.1.0](#v1.1.0) | |
| [AND-006](#and-006) | ★ | Courseware | Nutzende | [1.1.0](#v1.1.0) | |
| [AND-007](#and-007) |  | Suche in Nachrichten und Veranstaltungen | Nutzende | [1.1.0](#v1.1.0) | |
| [AND-008](#and-008) | ★ | Blubber bei schlechtem Netz | Nutzende | [1.1.0](#v1.1.0) | |
| [AND-009](#and-009) |  | Laden ohne Netz | Nutzende | [1.1.0](#v1.1.0) | |
| [AND-010](#and-010) |  | Termine und Stundenplan | Nutzende | [1.1.0](#v1.1.0) | |
| [AND-011](#and-011) |  | Dateien ansehen und scannen | Nutzende | [1.1.0](#v1.1.0) | |
| [AND-012](#and-012) |  | Aufbau der Einstellungen | Nutzende | [1.1.0](#v1.1.0) | |
| [AND-013](#and-013) |  | Gerät drehen | Nutzende | [1.1.0](#v1.1.0) | |
| [AND-014](#and-014) |  | Große Schrift und Vorlesen | Nutzende | [1.1.0](#v1.1.0) | |
| [AND-015](#and-015) | ★ | Mitteilungen im System verbieten | Nutzende | [1.1.0](#v1.1.0) | |
| [AND-016](#and-016) |  | Senden ohne Antwort von Stud.IP | Nutzende | [1.1.0](#v1.1.0) | |
| [AND-017](#and-017) |  | Angefangene Texte in Chat und Forum | Nutzende | [1.1.0](#v1.1.0) | |
| [AND-018](#and-018) |  | Kalender abonnieren | Nutzende | [1.1.0](#v1.1.0) | |
| [AND-019](#and-019) | ★ | Gerät in Stud.IP entfernen | Nutzende | [1.1.0](#v1.1.0) | |
| [AND-020](#and-020) | ★ | App-Version erkennen | Betreibende | [1.1.0](#v1.1.0) | |
| [AND-021](#and-021) | ★ | Echtheitsnachweis | Betreibende | [1.1.0](#v1.1.0) | |
| [AND-022](#and-022) |  | Abmelden kommt an | Betreibende | [1.1.0](#v1.1.0) | |
| [AND-023](#and-023) |  | Forum-Schalter | Betreibende | [1.1.0](#v1.1.0) | |

<a id="v1.1.0"></a>

## [1.1.0](CHANGELOG.md#v1.1.0) - 2026-12-28

### Für Nutzende

<a id="and-001"></a>

#### AND-001 ★ Verbinden

Changelog: [Neueste Dateien](CHANGELOG.md#zu-and-001-1) · [Verbindungsfehler](CHANGELOG.md#zu-and-001-2)

1. Die App per QR-Code verbinden (Stud.IP: Profil → Einstellungen → Stud.App Verbindung).
2. Abmelden und noch einmal über die Anmeldung im Browser verbinden.

**Erwartet:** Beides klappt. Gleich nach dem Anmelden erscheint die App in den Farben deiner Hochschule, und die Kacheln der Startseite füllen sich von selbst.  
**Wenn nicht:** siehe [Meldungen](#meldungen).

<a id="and-002"></a>

#### AND-002 Stud.IP unter einem Unterpfad

Changelog: [Stud.IP unter einem Pfad](CHANGELOG.md#zu-and-002-1)

Nur, wenn die Adresse deines Stud.IP einen Pfad hat, etwa `example.org/studip`.

1. Die Adresse mit Pfad eingeben oder aus dem Browser kopieren.

**Erwartet:** Die App findet deine Hochschule.

<a id="and-003"></a>

#### AND-003 ★ Abmelden

Changelog: [Späte Antworten](CHANGELOG.md#zu-and-003-1) · [Abgebrochene Anmeldung](CHANGELOG.md#zu-and-003-2) · [Abmelden während der Erneuerung](CHANGELOG.md#zu-and-003-3)

1. Einige Bereiche öffnen, dann abmelden, auch einmal während noch geladen wird.
2. In Stud.IP „Stud.App Verbindung“ öffnen.
3. Mit einem anderen Konto anmelden, falls vorhanden.

**Erwartet:** Das Gerät steht nicht mehr in der Liste. Vom vorigen Konto ist nichts zu sehen.  
**Gut zu wissen:** Ohne Netz erreicht die App den Server beim Abmelden nicht. Dann das Gerät in Stud.IP von Hand entfernen.

<a id="and-004"></a>

#### AND-004 ★ Startseite

Changelog: [Widget hinzufügen](CHANGELOG.md#zu-and-004-1) · [Verschobene Widgets](CHANGELOG.md#zu-and-004-2)

1. „Widget hinzufügen“ öffnen, Widgets ein- und ausschalten und umsortieren.
2. App beenden und neu öffnen.
3. Auf den Standard zurücksetzen.

**Erwartet:** Die Anordnung bleibt erhalten. Würde beim Zurücksetzen die Chat-Kachel verschwinden, fragt die App vorher nach, weil sie dabei die gespeicherten Chats löscht.

<a id="and-005"></a>

#### AND-005 Forum

Changelog: [Forum in der App](CHANGELOG.md#zu-and-005-1) · [Kachel „Forum“](CHANGELOG.md#zu-and-005-2) · [Schalter der Hochschule](CHANGELOG.md#zu-and-005-3) · [Widget „Neues im Forum“](CHANGELOG.md#zu-and-005-4)

Nur, wenn deine Hochschule das Forum für die App eingeschaltet hat. Sonst erscheint es nirgends, und das ist richtig so.

1. In den Veranstaltungen die Kachel „Forum“ öffnen und die Filter ausprobieren.
2. Eine Diskussion öffnen, antworten, zitieren und mit einem Emoji reagieren.
3. Das Widget „Neues im Forum“ einschalten und daraus eine Diskussion öffnen.

**Erwartet:** Deine Antwort steht auch in Stud.IP im Browser. Das Widget zeigt höchstens drei Diskussionen, Ungelesenes ist markiert. Ein Tipp auf eine Diskussion öffnet sie, ein Tipp daneben die Übersicht aller Foren.  
**Wenn nicht:** „Forum nur im Web“ heißt, dass dein Stud.IP dieses Forum nicht für die App freigibt. Du erreichst es im Browser.

<a id="and-006"></a>

#### AND-006 ★ Courseware

Changelog: [Gestaltung und Formeln](CHANGELOG.md#zu-and-006-1) · [Große Bilder](CHANGELOG.md#zu-and-006-2) · [Aktueller Stand](CHANGELOG.md#zu-and-006-3)

1. Eine Courseware mit Bildern, Tabellen und Formeln öffnen, hell und dunkel ansehen.
2. Ein Diagramm, eine Galerie oder Lernkarten antippen.
3. Eine Seite mit Formeln einmal laden, den Flugmodus einschalten und sie erneut öffnen.

**Erwartet:** Die Seite sieht aus wie im Browser gestaltet und bleibt im dunklen Modus lesbar. Formeln erscheinen auch ohne Netz. LTI-Inhalte und Zeichenflächen öffnen sich weiter im Browser, das ist beabsichtigt.

<a id="and-007"></a>

#### AND-007 Suche in Nachrichten und Veranstaltungen

Changelog: [Suche in den Veranstaltungen](CHANGELOG.md#zu-and-007-1) · [Nachrichtensuche](CHANGELOG.md#zu-and-007-2)

1. In den Nachrichten nach einer Person suchen, dann nach einem Wort ohne Treffer.
2. In den Veranstaltungen nach einer Veranstaltungsnummer und nach einer Lehrperson suchen.

**Erwartet:** Beides wird gefunden. Ohne Treffer bleibt das Suchfeld sichtbar.  
**Gut zu wissen:** Die Namen der Lehrenden lädt die App erst beim Suchen, der erste Versuch dauert deshalb etwas länger.

<a id="and-008"></a>

#### AND-008 ★ Blubber bei schlechtem Netz

Changelog: [Keine doppelten Nachrichten](CHANGELOG.md#zu-and-008-1) · [Reihenfolge](CHANGELOG.md#zu-and-008-2) · [Wartende Nachrichten](CHANGELOG.md#zu-and-008-3)

1. Den Flugmodus einschalten und eine Nachricht senden.
2. Die App beenden, den Flugmodus ausschalten und die App öffnen, ohne in den Chat zu gehen.
3. Zweimal nacheinander denselben Text senden.

**Erwartet:** Die erste Nachricht kommt genau einmal an, auch ohne den Chat zu öffnen. Die beiden gleichen Nachrichten kommen beide an.

<a id="and-009"></a>

#### AND-009 Laden ohne Netz

Changelog: [Meldung statt leerer Liste](CHANGELOG.md#zu-and-009-1) · [Abgebrochener Abgleich](CHANGELOG.md#zu-and-009-2)

1. Den Flugmodus einschalten und Termine, Nachrichten und Ankündigungen neu laden.
2. Den Flugmodus ausschalten und „Erneut versuchen“ antippen.

**Erwartet:** Die App sagt, dass sie nicht laden konnte, statt eine leere Liste zu zeigen. Danach erscheinen die Inhalte. Schon Geladenes bleibt offline sichtbar.

<a id="and-010"></a>

#### AND-010 Termine und Stundenplan

Changelog: [Terminliste](CHANGELOG.md#zu-and-010-1) · [Druckbild](CHANGELOG.md#zu-and-010-2)

1. Die Terminliste mit Stud.IP vergleichen.
2. Den Stundenplan drucken oder als PDF sichern.

**Erwartet:** Der nächste Termin steht oben. Der Ausdruck hat die Farben vom Bildschirm und nennt Zeit und Raum.

<a id="and-011"></a>

#### AND-011 Dateien ansehen und scannen

Changelog: [Vorschau](CHANGELOG.md#zu-and-011-1) · [Scannen](CHANGELOG.md#zu-and-011-2) · [Gründe beim Hochladen](CHANGELOG.md#zu-and-011-3)

1. Eine Datei antippen, in der Vorschau teilen und unter „Downloads“ sichern.
2. Ein Dokument scannen und den Kamerazugriff einmal ablehnen.
3. Eine Datei hochladen.

**Erwartet:** Die Vorschau zeigt Name und Größe. Nach dem Ablehnen führt ein Knopf zu den Einstellungen, die App stürzt nicht ab. Die hochgeladene Datei steht in ihrem Ordner.

<a id="and-012"></a>

#### AND-012 Aufbau der Einstellungen

Changelog: [Reihenfolge](CHANGELOG.md#zu-and-012-1) · [Link zur Website](CHANGELOG.md#zu-and-012-2)

1. Einstellungen öffnen.

**Erwartet:** Oben stehen Erscheinungsbild, Mitteilungen, Privatsphäre und Sprache, darunter der Schnellzugriff. Dort kommen zuerst die Kacheln deiner Hochschule, dann die von Stud.App. Die Website von Stud.App kann einen freiwilligen Spendenaufruf zeigen.

<a id="and-013"></a>

#### AND-013 Gerät drehen

Changelog: [Entwürfe](CHANGELOG.md#zu-and-013-1) · [Vorschau und Scans](CHANGELOG.md#zu-and-013-2) · [Suchtexte](CHANGELOG.md#zu-and-013-3)

1. Eine Nachricht beginnen und das Gerät drehen.
2. Einen Termin öffnen und das Gerät drehen.

**Erwartet:** Dein Text und die geöffnete Stelle bleiben erhalten.

<a id="and-014"></a>

#### AND-014 Große Schrift und Vorlesen

Changelog: [Zurück-Knopf](CHANGELOG.md#zu-and-014-1) · [Suchfelder](CHANGELOG.md#zu-and-014-2)

1. Im System die größte Schrift einstellen und Veranstaltungen, Dateien und Termine ansehen.
2. TalkBack einschalten und durch die Startseite gehen.

**Erwartet:** Titel und Uhrzeiten bleiben lesbar, nichts Wichtiges ist abgeschnitten. Jeder Knopf wird benannt und lässt sich auslösen.

<a id="and-015"></a>

#### AND-015 ★ Mitteilungen im System verbieten

Changelog: [Schalter für Mitteilungen](CHANGELOG.md#zu-and-015-1)

1. In der App unter Einstellungen → Mitteilungen einen Schalter einschalten.
2. In den Android-Einstellungen Mitteilungen für Stud.App verbieten und zur App zurückkehren.
3. Mitteilungen wieder erlauben.

**Erwartet:** Solange sie verboten sind, steht der Schalter auf „aus“, und die App sagt, warum. Danach gilt deine frühere Wahl wieder.

<a id="and-016"></a>

#### AND-016 Senden ohne Antwort von Stud.IP

Changelog: [Senden nicht bestätigt](CHANGELOG.md#zu-and-016-1)

Das lässt sich kaum gezielt auslösen, kann aber bei schlechtem Netz vorkommen.

1. Eine Nachricht senden und gleich danach den Flugmodus einschalten.
2. Erscheint „Senden nicht bestätigt“: Flugmodus ausschalten und noch einmal senden.

**Erwartet:** Dein Text bleibt stehen. Die App sieht zuerst in Stud.IP nach und sendet nur, was dort fehlt. Die Nachricht kommt einmal an.

<a id="and-017"></a>

#### AND-017 Angefangene Texte in Chat und Forum

Changelog: [Angefangene Texte](CHANGELOG.md#zu-and-017-1)

1. Im Chat einen Text beginnen und nicht senden.
2. Zwischendurch eine eigene Nachricht bearbeiten.

**Erwartet:** Der angefangene Text steht danach wieder im Eingabefeld.

<a id="and-018"></a>

#### AND-018 Kalender abonnieren

Changelog: [Kalender-Abo](CHANGELOG.md#zu-and-018-1)

Nur, wenn deine Hochschule das Kalender-Abo anbietet.

1. In den Terminen den Kalender abonnieren.
2. Den Kalender-Schlüssel zurücksetzen.

**Erwartet:** Die App fragt vor dem Zurücksetzen nach und bestätigt es danach. Das alte Abo erhält nichts mehr, ein neues funktioniert.

<a id="and-019"></a>

#### AND-019 ★ Gerät in Stud.IP entfernen

Changelog: [Entferntes Gerät](CHANGELOG.md#zu-and-019-1)

1. In Stud.IP unter „Stud.App Verbindung“ das Gerät entfernen.
2. In der App eine Liste neu laden.

**Erwartet:** Die App meldet sich ab, löscht ihre Daten und sagt, dass das Gerät entfernt wurde oder die Anmeldung abgelaufen ist. Neu verbinden geht sofort.

### Für Betreibende

<a id="and-020"></a>

#### AND-020 ★ App-Version erkennen

Changelog: [Fehlerangaben](CHANGELOG.md#zu-and-020-1)

1. In Stud.IP Admin → System → Stud.App → Fehler-Log öffnen.

**Erwartet:** Einträge der neuen App nennen die Version 1.1.0. Keine Einträge heißt: keine Fehler. Die Version steht nur im Fehler-Log, nicht in der Statistik.

<a id="and-021"></a>

#### AND-021 ★ Echtheitsnachweis

Changelog: [Echtheitsnachweis](CHANGELOG.md#zu-and-021-1) · [Falsche Uhr](CHANGELOG.md#zu-and-021-2)

1. In app-connect `APP_CONNECT_APP_ATTESTATION` auf `observe` stellen.
2. Die App aus dem Store neu verbinden.

**Erwartet:** In der Statistik steht unter „App-Nachweis“ eine Zeile `valid` mit der Kette `rkp` oder `factory`.  
**Gut zu wissen:** Selbst gebaute Apps ergeben `invalid`. Unter `enforce` werden sie abgelehnt, das ist beabsichtigt. Ausführlich: [AC-007](https://github.com/sys-cr/app-connect/blob/main/TESTCASES.md#ac-007).

<a id="and-022"></a>

#### AND-022 Abmelden kommt an

Changelog: [Abgebrochene Anmeldung](CHANGELOG.md#zu-and-003-2)

1. Ein Testgerät verbinden und in der App abmelden.

**Erwartet:** Das Gerät verschwindet aus „Stud.App Verbindung“, und die Zahl der verbundenen Geräte in der Statistik sinkt um eins.  
**Wenn nicht:** War das Gerät beim Abmelden offline, bleibt es stehen, bis es jemand entfernt oder die Verbindung abläuft.

<a id="and-023"></a>

#### AND-023 Forum-Schalter

Changelog: [Schalter der Hochschule](CHANGELOG.md#zu-and-005-3)

1. `APP_CONNECT_FEATURE_FORUM` ausgeschaltet lassen und die App neu öffnen.

**Erwartet:** Die App zeigt nirgends ein Forum. Einschalten und Grenzen: [AC-009](https://github.com/sys-cr/app-connect/blob/main/TESTCASES.md#ac-009).

<a id="nachschlagen"></a>

## Nachschlagen

<a id="meldungen"></a>

### Meldungen der App

| Meldung (sinngemäß) | Bedeutung | Was hilft |
|---|---|---|
| Code abgelaufen oder schon verwendet | Codes gelten fünf Minuten und einmal | Neuen Code erzeugen |
| Hochschule ist nicht erreichbar | Kein Netz oder falsche Adresse | Beides prüfen, später erneut versuchen |
| Stud.App-Anbindung nicht eingeschaltet | Deine Hochschule bietet die App nicht an, oder die Adresse stimmt nicht | Adresse prüfen, Support der Hochschule fragen |
| Zugang zur App wurde gesperrt | Die Hochschule hat die App für dein Konto gesperrt | Support der Hochschule, im Browser geht Stud.IP weiter |
| Konten mit Admin- oder Root-Rolle … | Einstellung der Hochschule | Stud.IP im Browser nutzen |
| Hochschule verlangt eine aktuelle Stud.App | Deine Version ist zu alt | Im Store aktualisieren, neu verbinden |
| … kann sich nicht als Stud.App ausweisen | App nicht aus dem Store oder Gerät ungeeignet | Aus dem Store installieren, sonst Support |
| Gerät wurde in Stud.IP entfernt oder Anmeldung abgelaufen | Die Verbindung wurde beendet | Neu verbinden. Warst du es nicht, in Stud.IP die Geräte prüfen |
| Mitteilungen sind für Stud.App nicht erlaubt | Das System verbietet sie | In den Systemeinstellungen erlauben |
| Senden nicht bestätigt | Stud.IP hat nicht geantwortet, vielleicht ist alles angekommen | Noch einmal senden, die App prüft zuerst, was fehlt |
| Etwas ist schiefgelaufen (Status, Code, Referenz) | Fehler im Stud.IP oder in der App | Später erneut versuchen, sonst die Angaben an den Support schicken |

### Einstellungen und Logs in Stud.IP

Dafür gibt es eigene [Testfälle in app-connect](https://github.com/sys-cr/app-connect/blob/main/TESTCASES.md).

<a id="pflege"></a>

## Diese Datei pflegen

- Neue Versionen kommen oben dazu, wie im [Changelog](CHANGELOG.md). Ältere Abschnitte bleiben stehen.
- Jeder Fall behält seine Nummer für immer. Der nächste neue bekommt die nächste freie Nummer, keine wird neu vergeben.
- Ändert eine Version das erwartete Ergebnis, wird der Fall an seiner Stelle berichtigt. Die Übersicht nennt die Version unter „Geändert“, und der neue Abschnitt führt ihn unter „Erneut testen“ auf.
- Fällt eine Funktion weg, bleibt der Fall mit dem Hinweis „Entfällt seit …“ stehen.
- Changelog und Testfall verweisen aufeinander. Der Eintrag im Changelog beginnt mit einem Anker `zu-and-…` und endet mit „Test: …“, der Fall nennt den Eintrag in der Zeile „Changelog“.
- Einträge ohne sichtbare Wirkung brauchen keinen Testfall.

---

## English

The [changelog](CHANGELOG.md) says what changed. This file shows how to try it out and what should come of it. It is meant for everybody who uses the app and, with cases of their own, for everybody who runs a Stud.IP.

Jump to: [All cases](#overview) · [Version 1.1.0](#v1.1.0-en) · [Reference](#reference) · [Maintaining this file](#maintaining)

<a id="overview"></a>

### All cases

★ is enough for a quick check after an update. "Changed" names the version in which the expected result last changed.

| Case | ★ | What | For | Since | Changed |
|---|---|---|---|---|---|
| [AND-001](#and-001-en) | ★ | Connecting | users | [1.1.0](#v1.1.0-en) | |
| [AND-002](#and-002-en) |  | Stud.IP below a path | users | [1.1.0](#v1.1.0-en) | |
| [AND-003](#and-003-en) | ★ | Signing out | users | [1.1.0](#v1.1.0-en) | |
| [AND-004](#and-004-en) | ★ | Home screen | users | [1.1.0](#v1.1.0-en) | |
| [AND-005](#and-005-en) |  | Forum | users | [1.1.0](#v1.1.0-en) | |
| [AND-006](#and-006-en) | ★ | Courseware | users | [1.1.0](#v1.1.0-en) | |
| [AND-007](#and-007-en) |  | Search in messages and courses | users | [1.1.0](#v1.1.0-en) | |
| [AND-008](#and-008-en) | ★ | Blubber with a bad connection | users | [1.1.0](#v1.1.0-en) | |
| [AND-009](#and-009-en) |  | Loading without a network | users | [1.1.0](#v1.1.0-en) | |
| [AND-010](#and-010-en) |  | Events and schedule | users | [1.1.0](#v1.1.0-en) | |
| [AND-011](#and-011-en) |  | Viewing and scanning files | users | [1.1.0](#v1.1.0-en) | |
| [AND-012](#and-012-en) |  | Order of the settings | users | [1.1.0](#v1.1.0-en) | |
| [AND-013](#and-013-en) |  | Rotating the device | users | [1.1.0](#v1.1.0-en) | |
| [AND-014](#and-014-en) |  | Large text and screen reader | users | [1.1.0](#v1.1.0-en) | |
| [AND-015](#and-015-en) | ★ | Forbidding notifications in the system | users | [1.1.0](#v1.1.0-en) | |
| [AND-016](#and-016-en) |  | Sending without an answer from Stud.IP | users | [1.1.0](#v1.1.0-en) | |
| [AND-017](#and-017-en) |  | Unfinished texts in chat and forum | users | [1.1.0](#v1.1.0-en) | |
| [AND-018](#and-018-en) |  | Subscribing to the calendar | users | [1.1.0](#v1.1.0-en) | |
| [AND-019](#and-019-en) | ★ | Removing a device in Stud.IP | users | [1.1.0](#v1.1.0-en) | |
| [AND-020](#and-020-en) | ★ | Recognising the app version | operators | [1.1.0](#v1.1.0-en) | |
| [AND-021](#and-021-en) | ★ | App check | operators | [1.1.0](#v1.1.0-en) | |
| [AND-022](#and-022-en) |  | Signing out reaches the server | operators | [1.1.0](#v1.1.0-en) | |
| [AND-023](#and-023-en) |  | Forum switch | operators | [1.1.0](#v1.1.0-en) | |

<a id="v1.1.0-en"></a>

### [1.1.0](CHANGELOG.md#v1.1.0-en) - 2026-12-28

#### For users

<a id="and-001-en"></a>

##### AND-001 ★ Connecting

Changelog: [Recent files](CHANGELOG.md#zu-and-001-1-en) · [Connection errors](CHANGELOG.md#zu-and-001-2-en)

1. Connect the app by QR code (Stud.IP: profile → settings → Stud.App connection).
2. Sign out and connect once more by signing in in the browser.

**Expected:** Both work. Right after signing in the app appears in the colours of your university, and the tiles on the home screen fill by themselves.  
**If not:** see [Messages](#messages-en).

<a id="and-002-en"></a>

##### AND-002 Stud.IP below a path

Changelog: [Stud.IP below a path](CHANGELOG.md#zu-and-002-1-en)

Only if the address of your Stud.IP has a path, such as `example.org/studip`.

1. Enter the address with its path or copy it from the browser.

**Expected:** The app finds your university.

<a id="and-003-en"></a>

##### AND-003 ★ Signing out

Changelog: [Late answers](CHANGELOG.md#zu-and-003-1-en) · [Cancelled sign-in](CHANGELOG.md#zu-and-003-2-en) · [Signing out during a renewal](CHANGELOG.md#zu-and-003-3-en)

1. Open a few areas, then sign out, once also while something is still loading.
2. Open "Stud.App connection" in Stud.IP.
3. Sign in with another account, if you have one.

**Expected:** The device is no longer in the list. Nothing of the previous account is visible.  
**Good to know:** Without a network the app cannot reach the server when signing out. Remove the device in Stud.IP by hand then.

<a id="and-004-en"></a>

##### AND-004 ★ Home screen

Changelog: [Add widget](CHANGELOG.md#zu-and-004-1-en) · [Moved widgets](CHANGELOG.md#zu-and-004-2-en)

1. Open "Add widget", switch widgets on and off and reorder them.
2. Quit the app and open it again.
3. Reset to the default.

**Expected:** The arrangement stays. If the chat tile would disappear when resetting, the app asks first, because it deletes the stored chats with it.

<a id="and-005-en"></a>

##### AND-005 Forum

Changelog: [Forum in the app](CHANGELOG.md#zu-and-005-1-en) · ["Forum" tile](CHANGELOG.md#zu-and-005-2-en) · [The university's switch](CHANGELOG.md#zu-and-005-3-en) · ["New in the forums" widget](CHANGELOG.md#zu-and-005-4-en)

Only if your university has switched the forum on for the app. Otherwise it appears nowhere, and that is correct.

1. Open the "Forum" tile in the courses and try the filters.
2. Open a discussion, reply, quote and react with an emoji.
3. Switch on the "New in the forums" widget and open a discussion from it.

**Expected:** Your reply also appears in Stud.IP in the browser. The widget shows three discussions at most, unread ones are marked. Tapping a discussion opens it, tapping beside it opens the overview of all forums.  
**If not:** "Forum on the web only" means that your Stud.IP does not offer this forum to the app. You can reach it in the browser.

<a id="and-006-en"></a>

##### AND-006 ★ Courseware

Changelog: [Design and formulas](CHANGELOG.md#zu-and-006-1-en) · [Large images](CHANGELOG.md#zu-and-006-2-en) · [Current state](CHANGELOG.md#zu-and-006-3-en)

1. Open a courseware with images, tables and formulas and look at it in light and dark mode.
2. Tap a chart, a gallery or flashcards.
3. Load a page with formulas once, switch on airplane mode and open it again.

**Expected:** The page looks as designed in the browser and stays readable in dark mode. Formulas appear without a network, too. LTI content and canvases still open in the browser, which is intended.

<a id="and-007-en"></a>

##### AND-007 Search in messages and courses

Changelog: [Search in courses](CHANGELOG.md#zu-and-007-1-en) · [Message search](CHANGELOG.md#zu-and-007-2-en)

1. Search the messages for a person, then for a word without a match.
2. Search the courses for a course number and for a teacher.

**Expected:** Both are found. Without a match the search field stays visible.  
**Good to know:** The app only loads the names of the teachers when you search, so the first attempt takes a little longer.

<a id="and-008-en"></a>

##### AND-008 ★ Blubber with a bad connection

Changelog: [No duplicate messages](CHANGELOG.md#zu-and-008-1-en) · [Order](CHANGELOG.md#zu-and-008-2-en) · [Waiting messages](CHANGELOG.md#zu-and-008-3-en)

1. Switch on airplane mode and send a message.
2. Quit the app, switch off airplane mode and open the app without going to the chat.
3. Send the same text twice in a row.

**Expected:** The first message arrives exactly once, even without opening the chat. Both of the equal messages arrive.

<a id="and-009-en"></a>

##### AND-009 Loading without a network

Changelog: [Message instead of an empty list](CHANGELOG.md#zu-and-009-1-en) · [Interrupted sync](CHANGELOG.md#zu-and-009-2-en)

1. Switch on airplane mode and reload events, messages and announcements.
2. Switch off airplane mode and tap "Try again".

**Expected:** The app says that it could not load instead of showing an empty list. Afterwards the content appears. What was loaded before stays visible offline.

<a id="and-010-en"></a>

##### AND-010 Events and schedule

Changelog: [List of events](CHANGELOG.md#zu-and-010-1-en) · [Printed layout](CHANGELOG.md#zu-and-010-2-en)

1. Compare the list of events with Stud.IP.
2. Print the schedule or save it as a PDF.

**Expected:** The next event is at the top. The printout has the colours of the screen and gives time and room.

<a id="and-011-en"></a>

##### AND-011 Viewing and scanning files

Changelog: [Preview](CHANGELOG.md#zu-and-011-1-en) · [Scanning](CHANGELOG.md#zu-and-011-2-en) · [Reasons when uploading](CHANGELOG.md#zu-and-011-3-en)

1. Tap a file, share it from the preview and save it to "Downloads".
2. Scan a document and refuse access to the camera once.
3. Upload a file.

**Expected:** The preview shows name and size. After refusing, a button leads to the settings, and the app does not crash. The uploaded file is in its folder.

<a id="and-012-en"></a>

##### AND-012 Order of the settings

Changelog: [Order](CHANGELOG.md#zu-and-012-1-en) · [Link to the website](CHANGELOG.md#zu-and-012-2-en)

1. Open the settings.

**Expected:** Appearance, notifications, privacy and language are at the top, quick access below. The tiles of your university come first there, then those of Stud.App. The website of Stud.App may show a voluntary appeal for donations.

<a id="and-013-en"></a>

##### AND-013 Rotating the device

Changelog: [Drafts](CHANGELOG.md#zu-and-013-1-en) · [Preview and scans](CHANGELOG.md#zu-and-013-2-en) · [Search texts](CHANGELOG.md#zu-and-013-3-en)

1. Start a message and rotate the device.
2. Open an event and rotate the device.

**Expected:** Your text and the place you had opened stay.

<a id="and-014-en"></a>

##### AND-014 Large text and screen reader

Changelog: [Back button](CHANGELOG.md#zu-and-014-1-en) · [Search fields](CHANGELOG.md#zu-and-014-2-en)

1. Set the largest text size in the system and look at courses, files and events.
2. Switch on TalkBack and move through the home screen.

**Expected:** Titles and times stay readable, nothing important is cut off. Every button is named and can be activated.

<a id="and-015-en"></a>

##### AND-015 ★ Forbidding notifications in the system

Changelog: [Notification switches](CHANGELOG.md#zu-and-015-1-en)

1. Switch on a switch in the app under Settings → Notifications.
2. Forbid notifications for Stud.App in the Android settings and return to the app.
3. Allow notifications again.

**Expected:** As long as they are forbidden, the switch is off, and the app says why. Afterwards your earlier choice applies again.

<a id="and-016-en"></a>

##### AND-016 Sending without an answer from Stud.IP

Changelog: [Sending not confirmed](CHANGELOG.md#zu-and-016-1-en)

This can hardly be triggered on purpose, but may happen with a bad connection.

1. Send a message and switch on airplane mode right afterwards.
2. If "Sending not confirmed" appears: switch off airplane mode and send again.

**Expected:** Your text stays in place. The app first looks in Stud.IP and only sends what is missing there. The message arrives once.

<a id="and-017-en"></a>

##### AND-017 Unfinished texts in chat and forum

Changelog: [Unfinished texts](CHANGELOG.md#zu-and-017-1-en)

1. Start a text in the chat and do not send it.
2. Edit a message of your own in between.

**Expected:** Afterwards the unfinished text is back in the input field.

<a id="and-018-en"></a>

##### AND-018 Subscribing to the calendar

Changelog: [Calendar subscription](CHANGELOG.md#zu-and-018-1-en)

Only if your university offers the calendar subscription.

1. Subscribe to the calendar in the events.
2. Reset the calendar key.

**Expected:** The app asks before resetting and confirms it afterwards. The old subscription receives nothing more, a new one works.

<a id="and-019-en"></a>

##### AND-019 ★ Removing a device in Stud.IP

Changelog: [Removed device](CHANGELOG.md#zu-and-019-1-en)

1. Remove the device in Stud.IP under "Stud.App connection".
2. Reload a list in the app.

**Expected:** The app signs out, deletes its data and says that the device was removed or the sign-in has expired. You can connect again right away.

#### For operators

<a id="and-020-en"></a>

##### AND-020 ★ Recognising the app version

Changelog: [Error details](CHANGELOG.md#zu-and-020-1-en)

1. Open Admin → System → Stud.App → Error log in Stud.IP.

**Expected:** Entries of the new app name version 1.1.0. No entries means no errors. The version is only in the error log, not in the statistics.

<a id="and-021-en"></a>

##### AND-021 ★ App check

Changelog: [App check](CHANGELOG.md#zu-and-021-1-en) · [Wrong clock](CHANGELOG.md#zu-and-021-2-en)

1. Set `APP_CONNECT_APP_ATTESTATION` to `observe` in app-connect.
2. Connect the app from the store again.

**Expected:** The statistics show a row `valid` with the chain `rkp` or `factory` under "App check".  
**Good to know:** Apps you built yourself result in `invalid`. Under `enforce` they are refused, which is intended. In detail: [AC-007](https://github.com/sys-cr/app-connect/blob/main/TESTCASES.md#ac-007-en).

<a id="and-022-en"></a>

##### AND-022 Signing out reaches the server

Changelog: [Cancelled sign-in](CHANGELOG.md#zu-and-003-2-en)

1. Connect a test device and sign out in the app.

**Expected:** The device disappears from "Stud.App connection", and the number of connected devices in the statistics drops by one.  
**If not:** If the device was offline when signing out, it stays until somebody removes it or the connection expires.

<a id="and-023-en"></a>

##### AND-023 Forum switch

Changelog: [The university's switch](CHANGELOG.md#zu-and-005-3-en)

1. Leave `APP_CONNECT_FEATURE_FORUM` switched off and open the app again.

**Expected:** The app shows no forum anywhere. Switching it on and its limits: [AC-009](https://github.com/sys-cr/app-connect/blob/main/TESTCASES.md#ac-009-en).

<a id="reference"></a>

### Reference

<a id="messages-en"></a>

#### Messages of the app

| Message (in essence) | Meaning | What helps |
|---|---|---|
| Code expired or already used | Codes are valid for five minutes and once | Create a new code |
| The university cannot be reached | No network or a wrong address | Check both, try again later |
| The Stud.App connection is not switched on | Your university does not offer the app, or the address is wrong | Check the address, ask the support of your university |
| Access to the app has been blocked | The university has blocked the app for your account | Support of the university, Stud.IP still works in the browser |
| Admin and root accounts … | A setting of the university | Use Stud.IP in the browser |
| Your university requires an up-to-date Stud.App | Your version is too old | Update in the store, connect again |
| … cannot prove that it is Stud.App | App not from the store or device not suitable | Install from the store, otherwise ask the support |
| The device was removed in Stud.IP or the sign-in has expired | The connection was ended | Connect again. If it was not you, check the devices in Stud.IP |
| Notifications are not allowed for Stud.App | The system forbids them | Allow them in the system settings |
| Sending not confirmed | Stud.IP did not answer, everything may have arrived | Send again, the app first checks what is missing |
| Something went wrong (status, code, reference) | An error in Stud.IP or in the app | Try again later, otherwise send the details to the support |

#### Settings and logs in Stud.IP

There are separate [test cases in app-connect](https://github.com/sys-cr/app-connect/blob/main/TESTCASES.md#english) for these.

<a id="maintaining"></a>

### Maintaining this file

- New versions are added at the top, as in the [changelog](CHANGELOG.md). Older sections stay.
- Every case keeps its number for good. The next new one gets the next free number, none is given twice.
- When a version changes the expected result, the case is corrected in its place. The overview names the version under "Changed", and the new section lists the case under "Test again".
- When a feature is dropped, the case stays with the note "Dropped in …".
- Changelog and test case point to each other. The entry in the changelog starts with an anchor `zu-and-…-en` and ends with "Test: …", the case names the entry in the line "Changelog".
- Entries without a visible effect need no test case.
