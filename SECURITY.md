# Sicherheitsrichtlinie

**Deutsch** · [English](#english)

## Unterstützte Versionen

Sicherheitskorrekturen gibt es für die jeweils neueste Version in Google Play
und auf der Release-Seite bei GitHub. Ältere Versionen bekommen keine
Korrekturen.

## Eine Schwachstelle melden

Bitte melde Sicherheitsprobleme **vertraulich**, nicht über öffentliche Issues:

- bevorzugt als private Meldung über **GitHub Security Advisories** („Report a
  vulnerability“ im Reiter **Security** dieses Repositories),
- alternativ per E-Mail an <admin@studapp2.de>

Bitte nenne die betroffene Version, die Schritte zur Reproduktion und die
Auswirkung, die du erwartest. Wir bestätigen den Eingang möglichst innerhalb
von 72 Stunden und stimmen die Veröffentlichung mit dir ab.

## Umfang

- OAuth-2.0-/PKCE-Ablauf und Aufbewahrung der Tokens
- Prüfung der Standortdaten, die `app-connect` liefert
- Prüfung der Eingaben aus JSON:API-Antworten
- Transportsicherheit (HTTPS, TLS)
- Lokale Speicherung, Datenexport und Löschung
- Documents-Provider und Widgets

Lücken in einer Stud.IP-Instanz oder im Plugin `app-connect` gehören zum
Stud.IP-Projekt beziehungsweise zum Repository `app-connect`.

## Dank

Wer eine Lücke meldet, wird auf Wunsch in den Release-Notes der Korrektur
genannt.

## English

### Supported versions

Security fixes are made for the latest release published in Google Play and
on the GitHub releases page. Older versions do not receive patches.

### Reporting a vulnerability

Please report security issues **privately**, not through public issues:

- Preferred: a private report through **GitHub security advisories**
  ("Report a vulnerability" in the **Security** tab of this repository).
- Alternatively: e-mail <admin@studapp2.de>

Please include the affected version, the steps to reproduce and the impact you
expect. We aim to acknowledge a report within 72 hours and coordinate the
disclosure with you.

### Scope

- OAuth 2.0 / PKCE flow and token storage
- Validation of the site data provided by `app-connect`
- Input validation of JSON:API responses
- Transport security (HTTPS, TLS)
- Local data storage, data export and deletion
- Document provider and widgets

Vulnerabilities in a Stud.IP instance or in the `app-connect` plugin belong to
the Stud.IP project or to the `app-connect` repository respectively.

### Credit

If you wish, reporters are credited in the release notes of the fix.
