# `:feature:settings`

**Deutsch** · [English](#english)

Einstellungen, die Datenschutz-Kurzfassung, die Rechtsseiten und der barrierearme Modus.

Bildschirme und ViewModels. Was sie zeigen, kommt über die Repository-Verträge in `:core`; nichts hier öffnet einen Socket oder eine Datenbank. Feature-Module hängen nicht voneinander ab – `:app` setzt sie zusammen. Einstieg: `SettingsScreen`.

**Hängt ab von** `:core`, `:ui` · **Tests** `./gradlew :feature:settings:test`

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../../docs/dev/README.md).

## English

Settings, the privacy summary, the legal pages and the low-barrier mode.

Screens and view models. What they show comes through the repository contracts in `:core`; nothing here opens a socket or a database. Feature modules do not depend on each other; `:app` puts them together. Entry point: `SettingsScreen`.

**Depends on** `:core`, `:ui` · **Tests** `./gradlew :feature:settings:test`

The whole module map, and how to build and test the app, is in the
[developer guide](../../docs/dev/README.md#english).
