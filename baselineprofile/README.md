# `:baselineprofile`

**Deutsch** · [English](#english)

Erzeugt das Baseline-Profil, das der Release-Build mitbringt, indem es die Wege abläuft, die eine Person direkt nach dem Start nimmt.

Läuft gegen einen Release-Build; das Ergebnis liegt im Repository und wird von `:app` eingebunden.

**Hängt ab von** `:app` zur Laufzeit · **Tests** `./gradlew :baselineprofile:connectedNonMinifiedReleaseAndroidTest`

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../docs/dev/README.md).

## English

Generates the baseline profile the release build ships with, by exercising the paths a person walks right after starting the app.

Runs against a release build; its output is checked in and consumed by `:app`.

**Depends on** `:app` at run time · **Tests** `./gradlew :baselineprofile:connectedNonMinifiedReleaseAndroidTest`

The whole module map, and how to build and test the app, is in the
[developer guide](../docs/dev/README.md#english).
