# `:feature:catalogue`

**Deutsch** · [English](#english)

Das Vorlesungsverzeichnis: der Studienbereichs-Baum, die Suche und eine Veranstaltung von außen gesehen.

Bildschirme und ViewModels. Was sie zeigen, kommt über die Repository-Verträge in `:core`; nichts hier öffnet einen Socket oder eine Datenbank. Feature-Module hängen nicht voneinander ab – `:app` setzt sie zusammen. Einstieg: `CatalogueScreen`.

**Hängt ab von** `:core`, `:ui` · **Tests** `./gradlew :feature:catalogue:test`

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../../docs/dev/README.md).

## English

The course catalogue: the study-area tree, the search and a course seen from outside.

Screens and view models. What they show comes through the repository contracts in `:core`; nothing here opens a socket or a database. Feature modules do not depend on each other; `:app` puts them together. Entry point: `CatalogueScreen`.

**Depends on** `:core`, `:ui` · **Tests** `./gradlew :feature:catalogue:test`

The whole module map, and how to build and test the app, is in the
[developer guide](../../docs/dev/README.md#english).
