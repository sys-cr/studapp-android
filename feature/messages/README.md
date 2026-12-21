# `:feature:messages`

**Deutsch** · [English](#english)

Das Postfach, das Nachrichtendetail und der Editor.

Bildschirme und ViewModels. Was sie zeigen, kommt über die Repository-Verträge in `:core`; nichts hier öffnet einen Socket oder eine Datenbank. Feature-Module hängen nicht voneinander ab – `:app` setzt sie zusammen. Einstieg: `MessagesScreen`.

**Hängt ab von** `:core`, `:ui` · **Tests** `./gradlew :feature:messages:test`

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../../docs/dev/README.md).

## English

The inbox, the message detail and the composer.

Screens and view models. What they show comes through the repository contracts in `:core`; nothing here opens a socket or a database. Feature modules do not depend on each other; `:app` puts them together. Entry point: `MessagesScreen`.

**Depends on** `:core`, `:ui` · **Tests** `./gradlew :feature:messages:test`

The whole module map, and how to build and test the app, is in the
[developer guide](../../docs/dev/README.md#english).
