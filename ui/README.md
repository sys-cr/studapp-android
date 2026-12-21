# `:ui`

**Deutsch** · [English](#english)

Das Design-System: die Compose-Bausteine, aus denen jeder Bildschirm besteht, das Material-3-Theme und die Design-Tokens in `DesignTokens.kt` – Abstände, Radien, Farben, Typografie.

Die Bausteine wissen nichts von Stud.IP. Sie bekommen, was sie zeigen, als Parameter; sie laden es nicht. Ein Baustein, den genau ein Bildschirm benutzt, bleibt besser bei diesem Bildschirm, bis ein zweiter ihn will.

**Hängt ab von** `:core` (api) · **Tests** `./gradlew :ui:test`

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../docs/dev/README.md).

## English

The design system: the Compose components every screen is built from, the Material 3 theme and the design tokens in `DesignTokens.kt`: spacing, radii, colours, typography.

Components know nothing about Stud.IP. They take what they show as parameters; they do not load it. A component used by exactly one screen is better kept next to that screen until a second one wants it.

**Depends on** `:core` (api) · **Tests** `./gradlew :ui:test`

The whole module map, and how to build and test the app, is in the
[developer guide](../docs/dev/README.md#english).
