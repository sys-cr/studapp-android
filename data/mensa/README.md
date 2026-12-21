# `:data:mensa`

**Deutsch** · [English](#english)

Der Mensaplan von OpenMensa, nur dort genutzt, wo der Standort eine Mensa einträgt, mit einem eigenen Zwischenspeicher.

Die einzige Stelle der App, die mit einem anderen Dienst spricht als dem Stud.IP der Hochschule. Sie bleibt optional: ohne eingetragene Mensa läuft hier nichts.

**Hängt ab von** `:core`, `:data:net` · **Tests** `./gradlew :data:mensa:test`

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../../docs/dev/README.md).

## English

The canteen menu from OpenMensa, used only where the site configures a canteen, with a cache of its own.

The one place in the app that talks to a service other than the university's Stud.IP. It stays optional: without a configured canteen nothing here runs.

**Depends on** `:core`, `:data:net` · **Tests** `./gradlew :data:mensa:test`

The whole module map, and how to build and test the app, is in the
[developer guide](../../docs/dev/README.md#english).
