# `:data:testing`

**Deutsch** · [English](#english)

Gemeinsames Testmaterial: ein Server, der absichtlich scheitert (`FaultyServer`), die Transportfehler, die er ausliefert, aufzeichnende Fakes und die Invarianten, die jedes Modul dagegen prüft.

Nur für Tests. Kein Produktionsmodul hängt davon ab; es gibt das Modul, damit jedes andere dasselbe Verhalten unter denselben Fehlern nachweist.

**Hängt ab von** `:data:jsonapi` (api) · Wird von den Tests der anderen Module benutzt; eigene hat es keine.

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../../docs/dev/README.md).

## English

Shared test material: a server that fails on purpose (`FaultyServer`), the transport faults it serves, recording fakes and the invariants every module checks against them.

Test-only. No production module depends on this one; it exists so that each module proves the same behaviour under the same failures.

**Depends on** `:data:jsonapi` (api) · Used by the other modules' tests; it has none of its own.

The whole module map, and how to build and test the app, is in the
[developer guide](../../docs/dev/README.md#english).
