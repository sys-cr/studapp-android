# `:data:jsonapi`

**Deutsch** · [English](#english)

Der Client für die JSON:API von Stud.IP und für die Routen von `app-connect`: `JsonApiClient`, das Decoding der Ressourcen, die ETag-Behandlung, die Standort-Discovery (`DiscoveryClient`, `DiscoveryParser`), die Geräteregistrierung und der Aktivitäts-Stream.

Clients geben Domänentypen aus `:core` oder einfache Daten zurück; sie halten nichts vor und entscheiden nicht, wann gerufen wird. Eine neue `app-connect`-Route kommt hier als kleiner Client an, dazu ein typisiertes Feld an `Organization`, gelesen in genau einer gemeldeten Version.

**Hängt ab von** `:core`, `:data:net` · **Tests** `./gradlew :data:jsonapi:test`

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../../docs/dev/README.md).

## English

The client for the Stud.IP JSON:API and for the `app-connect` routes: `JsonApiClient`, resource decoding, ETag handling, the site discovery (`DiscoveryClient`, `DiscoveryParser`), device registration and the activity stream.

Clients return domain types from `:core` or plain data; they never cache and never decide when to call. A new `app-connect` route arrives here as a small client plus a typed field on `Organization`, parsed in exactly one announced version.

**Depends on** `:core`, `:data:net` · **Tests** `./gradlew :data:jsonapi:test`

The whole module map, and how to build and test the app, is in the
[developer guide](../../docs/dev/README.md#english).
