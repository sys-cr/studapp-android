# `:feature:forum`

**Deutsch** · [English](#english)

Forum einer Veranstaltung: die Diskussionsliste mit Suche und Filter, eine Diskussion mit Antwort, Zitat und Reaktionen, und der Rückfall auf das Web-Forum. Dazu die Übersicht über die Foren aller aktuellen Veranstaltungen.

Bildschirme und ViewModels. Was sie zeigen, kommt über die Repository-Verträge in `:core`; nichts hier öffnet einen Socket oder eine Datenbank. Feature-Module hängen nicht voneinander ab, `:app` setzt sie zusammen. Einstieg: `ForumRoot` und `ForumOverviewRoot`.

**Hängt ab von** `:core`, `:ui`, `:data:sync` · **Tests** `./gradlew :feature:forum:test`

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../../docs/dev/README.md).

## English

A course's forum: the thread list with search and filter, a thread with replies, quotations and reactions, and the fallback to the web forum. Also the overview of the forums of all current courses.

Screens and view models. What they show comes through the repository contracts in `:core`; nothing here opens a socket or a database. Feature modules do not depend on each other; `:app` puts them together. Entry points: `ForumRoot` and `ForumOverviewRoot`.

**Depends on** `:core`, `:ui`, `:data:sync` · **Tests** `./gradlew :feature:forum:test`

The whole module map, and how to build and test the app, is in the
[developer guide](../../docs/dev/README.md#english).
