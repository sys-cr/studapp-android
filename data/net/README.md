# `:data:net`

**Deutsch** · [English](#english)

Der gehärtete HTTP-Client, auf dem jedes andere Datenmodul aufsetzt: nur HTTPS, TLS 1.3 bevorzugt, TLS 1.2 als Mindestversion, kein Klartext außer dem Loopback, den ein Entwickler-Build nutzen darf.

Nur Transport. Nichts hier weiß, was geholt wird.

**Hängt ab von** nichts · **Tests** `./gradlew :data:net:test`

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../../docs/dev/README.md).

## English

The hardened HTTP client every other data module builds on: HTTPS only, TLS 1.3 preferred, TLS 1.2 as the minimum, no cleartext except the loopback a developer build may use.

Transport only. Nothing here knows what is being fetched.

**Depends on** nothing · **Tests** `./gradlew :data:net:test`

The whole module map, and how to build and test the app, is in the
[developer guide](../../docs/dev/README.md#english).
