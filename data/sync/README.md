# `:data:sync`

**Deutsch** · [English](#english)

Die Abstimmung zwischen Server und lokalem Speicher: der erste Abgleich nach dem Anmelden und die Blubber-Sync-Engine mit ihrem Ausgang.

Entscheidet, wann etwas geholt oder gesendet wird – nicht, wie es geholt wird oder wo es liegt.

**Hängt ab von** `:core`, `:data:jsonapi`, `:data:persistence` · **Tests** `./gradlew :data:sync:test`

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../../docs/dev/README.md).

## English

Coordination between the server and the local store: the bootstrap after signing in and the Blubber sync engine with its outbox.

Decides when something is fetched or sent, not how it is fetched or where it is kept.

**Depends on** `:core`, `:data:jsonapi`, `:data:persistence` · **Tests** `./gradlew :data:sync:test`

The whole module map, and how to build and test the app, is in the
[developer guide](../../docs/dev/README.md#english).
