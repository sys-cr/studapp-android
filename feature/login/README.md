# `:feature:login`

**Deutsch** · [English](#english)

Der Verbinden-Bildschirm: QR-Scan, Adresseingabe, Bestätigung des Standorts, Kopplung und die OAuth-Anmeldung.

Bildschirme und ViewModels. Was sie zeigen, kommt über die Repository-Verträge in `:core`; nichts hier öffnet einen Socket oder eine Datenbank. Feature-Module hängen nicht voneinander ab – `:app` setzt sie zusammen. Einstieg: `ConnectScreen`.

**Hängt ab von** `:core`, `:ui` · **Tests** `./gradlew :feature:login:test`

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../../docs/dev/README.md).

## English

The connect screen: QR scan, address entry, confirming the site, pairing and the OAuth sign-in flow.

Screens and view models. What they show comes through the repository contracts in `:core`; nothing here opens a socket or a database. Feature modules do not depend on each other; `:app` puts them together. Entry point: `ConnectScreen`.

**Depends on** `:core`, `:ui` · **Tests** `./gradlew :feature:login:test`

The whole module map, and how to build and test the app, is in the
[developer guide](../../docs/dev/README.md#english).
