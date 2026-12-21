# `:data:persistence`

**Deutsch** · [English](#english)

Der lokale Speicher: die Room-Datenbank mit ihren DAOs und Entities und die Repository-Implementierungen, die die Bildschirme auch ohne Netz arbeiten lassen.

Repositories geben Domänentypen heraus, nie Entities. Jede Zeile trägt ihren Standort, und das Aufräumen beim Abmelden muss leeren können, was hier geschrieben wird – eine neue Tabelle ist deshalb auch ein neuer Eintrag in der Speicher-Inventur der App.

**Hängt ab von** `:core`, `:data:jsonapi`, `:data:net` · **Tests** `./gradlew :data:persistence:test`

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../../docs/dev/README.md).

## English

The local store: the Room database, its DAOs and entities, and the repository implementations that keep the screens working without a network.

Repositories hand out domain types, never entities. Every row carries its site, and the sign-out teardown has to be able to empty what is written here: a new table is also a new entry in the app's storage inventory.

**Depends on** `:core`, `:data:jsonapi`, `:data:net` · **Tests** `./gradlew :data:persistence:test`

The whole module map, and how to build and test the app, is in the
[developer guide](../../docs/dev/README.md#english).
