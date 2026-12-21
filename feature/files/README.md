# `:feature:files`

**Deutsch** · [English](#english)

Der Dateibrowser, Download und Upload und der Dokumentenscanner mit der Texterkennung auf dem Gerät.

Bildschirme und ViewModels. Was sie zeigen, kommt über die Repository-Verträge in `:core`; nichts hier öffnet einen Socket oder eine Datenbank. Feature-Module hängen nicht voneinander ab – `:app` setzt sie zusammen. Einstieg: `FilesScreen`.

**Hängt ab von** `:core`, `:ui` · **Tests** `./gradlew :feature:files:test`

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../../docs/dev/README.md).

## English

The file browser, download and upload, and the document scanner with its on-device text recognition.

Screens and view models. What they show comes through the repository contracts in `:core`; nothing here opens a socket or a database. Feature modules do not depend on each other; `:app` puts them together. Entry point: `FilesScreen`.

**Depends on** `:core`, `:ui` · **Tests** `./gradlew :feature:files:test`

The whole module map, and how to build and test the app, is in the
[developer guide](../../docs/dev/README.md#english).
