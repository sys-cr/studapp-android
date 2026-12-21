# `:core`

**Deutsch** · [English](#english)

Die Domäne: Typen wie `Organization` und `Course`, die Funktionsschlüssel, die ein Standort meldet, die Rollenauflösung, die Regeln, die ohne Server entscheiden, und die Repository-Verträge, die jedes andere Modul erfüllt oder benutzt.

Reines Kotlin. Kein Android-Framework, keine Persistenz, kein Netz, kein Compose – deshalb sind die Regeln hier ohne Gerät prüfbar. Ein Typ, den nur ein Bildschirm braucht, gehört nicht hierher.

**Hängt ab von** nichts · **Tests** `./gradlew :core:test`

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../docs/dev/README.md).

## English

The domain: types such as `Organization` and `Course`, the feature keys a site announces, role resolution, the policies that decide things without a server, and the repository contracts every other module implements or consumes.

Plain Kotlin. No Android framework, no persistence, no network, no Compose, which is what makes the rules here testable without a device. A type that only one screen needs does not belong here.

**Depends on** nothing · **Tests** `./gradlew :core:test`

The whole module map, and how to build and test the app, is in the
[developer guide](../docs/dev/README.md#english).
