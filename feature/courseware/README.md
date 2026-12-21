# `:feature:courseware`

**Deutsch** · [English](#english)

Die Courseware einer Veranstaltung, nur lesend: Lerneinheiten, der Seitenbaum und Seiten mit ihren Blöcken, wo der Standort `courseware` meldet.

Bildschirme und ViewModels. Was sie zeigen, kommt über die Repository-Verträge in `:core`; nichts hier öffnet einen Socket oder eine Datenbank. Feature-Module hängen nicht voneinander ab – `:app` setzt sie zusammen. Einstieg: `CoursewareRoot`.

**Hängt ab von** `:core`, `:ui` · **Tests** `./gradlew :feature:courseware:test`

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../../docs/dev/README.md).

## English

Courseware of a course, read only: units, the page tree and pages with their blocks, where the site reports `courseware`.

Screens and view models. What they show comes through the repository contracts in `:core`; nothing here opens a socket or a database. Feature modules do not depend on each other; `:app` puts them together. Entry point: `CoursewareRoot`.

**Depends on** `:core`, `:ui` · **Tests** `./gradlew :feature:courseware:test`

The whole module map, and how to build and test the app, is in the
[developer guide](../../docs/dev/README.md#english).
