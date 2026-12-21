# `:app`

**Deutsch** · [English](#english)

Die Anwendung selbst: der Compose-Einstieg (`MainActivity`, `StudApp2Application`), die Fünf-Tab-Schale mit Navigation und Overlays, die Koin-Module, die alle anderen Module zusammenstecken, die Hintergrund-Aktualisierung samt lokaler Mitteilungen, das Startbildschirm-Widget, der Documents-Provider und die Systemsuche.

Das einzige Modul, das alle anderen kennt. Ein Feature-Modul greift nie auf ein anderes Feature-Modul zu; wo zwei sich treffen, treffen sie sich hier. Was ein zweiter Bildschirm brauchen könnte, gehört stattdessen nach `:core`, `:ui` oder in ein `:data:*`-Modul.

**Hängt ab von** alle anderen Module · **Tests** `./gradlew :app:test :app:verifyRoborazziDebug`

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../docs/dev/README.md).

## English

The application itself: the Compose entry (`MainActivity`, `StudApp2Application`), the five-tab shell with its navigation and overlays, the Koin modules that wire every other module together, background refresh and local notifications, the home-screen widget, the document provider and the system search.

This is the only module that knows all the others. A feature module never reaches for another feature module; where two of them meet, they meet here. Anything a second screen could want belongs in `:core`, `:ui` or a `:data:*` module instead.

**Depends on** every other module · **Tests** `./gradlew :app:test :app:verifyRoborazziDebug`

The whole module map, and how to build and test the app, is in the
[developer guide](../docs/dev/README.md#english).
