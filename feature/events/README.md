# `:feature:events`

**Deutsch** · [English](#english)

Die Terminliste, der Stundenplan, das Termindetail, der Kalender-Export und das Kalender-Abo.

Bildschirme und ViewModels. Was sie zeigen, kommt über die Repository-Verträge in `:core`; nichts hier öffnet einen Socket oder eine Datenbank. Feature-Module hängen nicht voneinander ab – `:app` setzt sie zusammen. Einstieg: `EventsScreen`.

**Hängt ab von** `:core`, `:ui` · **Tests** `./gradlew :feature:events:test`

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../../docs/dev/README.md).

## English

The event list, the weekly timetable, the event detail, the calendar export and the calendar subscription.

Screens and view models. What they show comes through the repository contracts in `:core`; nothing here opens a socket or a database. Feature modules do not depend on each other; `:app` puts them together. Entry point: `EventsScreen`.

**Depends on** `:core`, `:ui` · **Tests** `./gradlew :feature:events:test`

The whole module map, and how to build and test the app, is in the
[developer guide](../../docs/dev/README.md#english).
