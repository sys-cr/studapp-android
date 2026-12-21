# `:data:auth`

**Deutsch** · [English](#english)

Das Anmelden und alles, was das Gerät sich dazu merken muss: `AuthService` (AppAuth-Android, OAuth 2.0 mit PKCE), der Token-Speicher, dessen Werte mit AES-GCM unter einem Keystore-Schlüssel versiegelt sind, der Speicher für den Kalender-Schlüssel, die Sitzung und die App-Einstellungen.

Geheimnisse verlassen dieses Modul nie lesbar, und nichts hier protokolliert einen Wert. Jede Einstellung gehört zu einem Standort, damit das Abmelden an einem Standort keine Daten eines anderen zurücklässt.

**Hängt ab von** `:core`, `:data:net` · **Tests** `./gradlew :data:auth:test`

Die vollständige Modulkarte und die Befehle zum Bauen und Testen stehen im
[Entwickler-Handbuch](../../docs/dev/README.md).

## English

Signing in and everything the device must remember about it: `AuthService` (AppAuth-Android, OAuth 2.0 with PKCE), the token store whose values are sealed with AES-GCM under a Keystore key, the iCal key store, the session and the app preferences.

Secrets never leave this module in readable form, and nothing here logs a value. Every preference is scoped per site, so signing out of one site cannot leave data of another behind.

**Depends on** `:core`, `:data:net` · **Tests** `./gradlew :data:auth:test`

The whole module map, and how to build and test the app, is in the
[developer guide](../../docs/dev/README.md#english).
