# Hinweise für Betreiber: Stud.App Android

**Deutsch** · [English](#english)

Diese Seite richtet sich an **Stud.IP-Administratorinnen und -Administratoren**, die
Stud.App an ihrer Hochschule anbieten möchten.

## Voraussetzung: das Stud.IP-Plugin `app-connect`

Die App enthält keine Standortdaten und nutzt keinen zentralen Dienst. Alles
Standortspezifische stellt das Stud.IP-Plugin **`app-connect`** bereit:

- einen öffentlichen OAuth-2.0-Client für die App (Authorization Code mit PKCE
  S256, kein Client-Secret),
- das Discovery-Dokument unter `GET /jsonapi.php/v1/app-connect/discovery`
  (bei einer Installation unter einem Pfad wie `/studip` unter
  `/studip/jsonapi.php/v1/app-connect/discovery`) mit den öffentlichen Angaben
  der Instanz (Name, Endpunkte, Branding, Links),
- die Feature-Registry: welche Bereiche die App an diesem Standort anzeigt.

Die App spricht danach mit der Stud.IP-Instanz der Hochschule (JSON:API über
OAuth 2.0). Einzige Ausnahme: Ist in `app-connect` eine Mensa eingerichtet, lädt sie den
Speiseplan von OpenMensa (`openmensa.org`), das dabei die IP-Adresse und die Kennung der Mensa
erhält. Nutzdaten bleiben auf dem Gerät.

## Installation und Konfiguration

Installation, Aktivierung, Konfiguration und Betrieb von `app-connect` sind im
Repository **`app-connect`** dokumentiert (Verzeichnis `docs/admin/`). Dort
finden sich auch die Scopes des angelegten Clients und ein Textbaustein für die
Datenschutzerklärung der Hochschule.

## Technische Eckdaten der App

| Punkt | Wert |
|---|---|
| Stud.IP-Version | 6.0 oder neuer |
| Version von `app-connect` | 1.3.1 oder neuer empfohlen, siehe unten |
| Redirect-URI der App | `de.studapp2.open:/oauth2/callback` |
| Transport | HTTPS; TLS 1.3 empfohlen, TLS 1.2 Mindestversion |
| Android-Version | Android 13 (API 33) oder neuer |

Die Feature-Registry entscheidet nur über die **Anzeige** in der App. Sie ist
kein Zugriffsschutz; Berechtigungen regeln weiterhin Stud.IP-Rechte und Scopes.

### Version von `app-connect`

Die App liest aus dem Discovery-Dokument, was das Plugin anbietet, und zeigt nur
das. Mit einer älteren Version fehlen deshalb Funktionen. Zwei Dinge kommen mit
1.3.1:

- **Forum:** Den Schalter `APP_CONNECT_FEATURE_FORUM` gibt es ab 1.3.1. Davor
  zeigt die App nichts vom Forum.
- **Verlorene Antwort beim Erneuern der Anmeldung:** Kommt die Antwort nicht an,
  versucht es die App mit demselben Token noch einmal. Ab 1.3.1 nimmt das Plugin
  das innerhalb einer Minute an.

## Was Nutzende von der Konfiguration sehen

| Einstellung in `app-connect` | Verhalten der App |
|---|---|
| Hinweistext (`instance.disclaimer`) | Erscheint nach dem Verbinden und muss bestätigt werden; erneut nach jeder Textänderung. Wer ihn beim Erzeugen des QR-Codes bestätigt hat, wird nicht noch einmal gefragt (`app_connect_disclaimer` in der Token-Antwort der Kopplung). Die App wählt Deutsch oder Englisch nach ihrer Sprache. |
| Person gesperrt (`app-connect-access-blocked`) | Die App meldet ab, löscht die lokalen Daten der Hochschule und nennt den Grund. Beim Verbinden nennt sie ihn ebenfalls und bietet keinen neuen Versuch an. |
| Admin und root ausgeschlossen (`app-connect-access-privileged`) | Wie bei einer Sperre, mit eigenem Text. |
| Gerät auf der Seite „Stud.App Verbindung“ entfernt | Die App löscht die lokalen Daten der Hochschule bei der nächsten Anfrage und sagt, dass das Gerät entfernt wurde. |
| Support-Adresse (`instance.supportEmail`) | Ziel der vorbereiteten E-Mail im Fehlerhinweis. Ohne Adresse lassen sich die Angaben nur kopieren. |

Den Grund einer Sperre nennt der Token-Endpunkt im Feld `app_connect_code`, die
JSON:API in `errors[0].code`. Liefert eine ältere Fassung des Plugins das Feld
nicht, meldet die App bei abgelaufenem Zugriffstoken stattdessen, das Gerät sei
entfernt worden.

**Fehlermeldungen aus der App.** Bei einem Serverfehler zeigt die App HTTP-Status,
Fehlercode und, falls vorhanden, die Referenz aus `errors[0].id`. Unter dieser
Referenz steht der Fehler im Protokoll von `app-connect`. Antworten mit 502, 503
oder 504 ohne Code des Plugins gelten als Wartung und werden nicht gemeldet.

**Versionskopf.** Die App sendet `X-App-Version` mit ihrer Versionsnummer an die
Discovery, die OAuth-Endpunkte und die JSON:API der Hochschule. Dateidownloads,
Bilder und die Anmeldeseite im Browser tragen ihn nicht.

## English

This page is for **Stud.IP administrators** who want to offer Stud.App at
their university.

### Requirement: the Stud.IP plugin `app-connect`

The app contains no site data and uses no central service. Everything
site-specific is provided by the Stud.IP plugin **`app-connect`**:

- a public OAuth 2.0 client for the app (authorization code with PKCE S256,
  no client secret),
- the discovery document at `GET /jsonapi.php/v1/app-connect/discovery` (for
  an installation below a path such as `/studip` at
  `/studip/jsonapi.php/v1/app-connect/discovery`) with the public data of the
  instance (name, endpoints, branding, links),
- the feature registry: which areas the app shows at this site.

After that the app talks to the university's Stud.IP instance (JSON:API over OAuth
2.0). The one exception: if a canteen is set up in `app-connect`, the app loads the menu from
OpenMensa (`openmensa.org`), which receives the IP address and the canteen's identifier. User
data stays on the device.

### Installation and configuration

Installing, activating, configuring and operating `app-connect` is documented in
the **`app-connect`** repository (directory `docs/admin/`). It also lists the
scopes of the created client and a text module for the university's privacy
policy.

### Technical facts about the app

| Item | Value |
|---|---|
| Stud.IP version | 6.0 or later |
| Version of `app-connect` | 1.3.1 or later recommended, see below |
| App redirect URI | `de.studapp2.open:/oauth2/callback` |
| Transport | HTTPS; TLS 1.3 recommended, TLS 1.2 minimum |
| Android version | Android 13 (API 33) or later |

The feature registry only controls what the app **displays**. It is not an
access control mechanism; access is still governed by Stud.IP permissions and
scopes.

#### Version of `app-connect`

The app reads from the discovery document what the plugin offers and shows only
that, so an older version means fewer features. Two things come with 1.3.1:

- **Forum:** the switch `APP_CONNECT_FEATURE_FORUM` exists from 1.3.1 on. Before
  that, the app shows nothing of the forum.
- **Lost answer when renewing the sign-in:** when the answer does not arrive, the
  app tries again with the same token. From 1.3.1 on, the plugin accepts this
  within a minute.

### What people see of the configuration

| Setting in `app-connect` | Behaviour of the app |
|---|---|
| Notice text (`instance.disclaimer`) | Appears after connecting and has to be confirmed; again after every change of the text. Whoever confirmed it when creating the QR code is not asked again (`app_connect_disclaimer` in the token answer of the pairing). The app picks German or English by its own language. |
| Person blocked (`app-connect-access-blocked`) | The app signs out, deletes the university's local data and names the reason. While connecting it names the reason too and offers no retry. |
| Admin and root kept out (`app-connect-access-privileged`) | As for a block, with its own text. |
| Device removed on the "Stud.App connection" page | The app deletes the university's local data on its next request and says that the device was removed. |
| Support address (`instance.supportEmail`) | Recipient of the prepared e-mail in the problem notice. Without an address the details can only be copied. |

The token endpoint names the reason of a block in the member `app_connect_code`,
the JSON:API in `errors[0].code`. If an older plugin does not send the member, the
app says that the device was removed instead once the access token has run out.

**Problems reported from the app.** For a server error the app shows the HTTP
status, the error code and, if there is one, the reference from `errors[0].id`. The
log of `app-connect` lists the error under that reference. Answers with 502, 503 or
504 without a code of the plugin count as maintenance and are not reported.

**Version header.** The app sends `X-App-Version` with its version number to the
university's discovery, OAuth endpoints and JSON:API. File downloads, pictures and
the sign-in page in the browser do not carry it.
