# `:feature:blubber`

**Deutsch** · [English](#english)

Chat: die Liste der Unterhaltungen, ein Kanal, der neue Direktchat und seine Teilnehmenden.

Bildschirme und ViewModels. Was sie zeigen, kommt über die Repository-Verträge in `:core`; nichts hier öffnet einen Socket oder eine Datenbank. Feature-Module hängen nicht voneinander ab – `:app` setzt sie zusammen. Einstieg: `BlubberListScreen`.

**Hängt ab von** `:core`, `:ui`, `:data:sync` · **Tests** `./gradlew :feature:blubber:test`

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../../docs/dev/README.md).

## English

Chat: the conversation list, a channel, starting a direct chat and its participants.

Screens and view models. What they show comes through the repository contracts in `:core`; nothing here opens a socket or a database. Feature modules do not depend on each other; `:app` puts them together. Entry point: `BlubberListScreen`.

**Depends on** `:core`, `:ui`, `:data:sync` · **Tests** `./gradlew :feature:blubber:test`

The whole module map, and how to build and test the app, is in the
[developer guide](../../docs/dev/README.md#english).
