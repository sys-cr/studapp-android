# `build-logic`

**Deutsch** · [English](#english)

Die Convention-Plugins, die jedes Modul anwendet, statt seine Build-Datei zu
wiederholen: `studapp.android.application`, `studapp.android.library`,
`studapp.android.compose`, `studapp.android.feature` und
`studapp.android.test`. SDK-Stände, das Java-Ziel, der Test-Runner und die gemeinsamen
Abhängigkeiten eines Feature-Moduls werden hier einmal entschieden.

Ein eingebundener Build: Er wird vor dem Projekt übersetzt und gehört nicht zur
App. Braucht ein Modul etwas, das jedes Modul seiner Art braucht, ändert das ein
Plugin hier und nicht die eigene `build.gradle.kts`.

**Hängt ab von** nichts im Projekt · Tests hat es keine; der Projekt-Build ist die Probe.

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../docs/dev/README.md).

## English

The convention plugins every module applies instead of repeating its build file:
`studapp.android.application`, `studapp.android.library`,
`studapp.android.compose`, `studapp.android.feature` and
`studapp.android.test`. SDK levels, the Java target, the test runner and the shared
dependencies of a feature module are decided here, once.

An included build: it is compiled before the project and is not part of the app.
A module that needs something every module of its kind needs changes a plugin
here rather than its own `build.gradle.kts`.

**Depends on** nothing in the project · no tests of its own; the project build is the proof.

The whole module map, and how to build and test the app, is in the
[developer guide](../docs/dev/README.md#english).
