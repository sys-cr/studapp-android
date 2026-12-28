# Änderungen

**Deutsch** · [English](#english)

Alle nennenswerten Änderungen stehen in dieser Datei. Das Format folgt
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), die Versionierung
[Semantic Versioning](https://semver.org/).

<a id="v1.1.0"></a>

## [1.1.0] – 2026-12-28

Zum Ausprobieren: [Testfälle zu 1.1.0](TESTCASES.md#v1.1.0)

### Hinzugefügt

- <a id="zu-and-006-1"></a>Courseware erscheint so, wie die Lehrenden sie gestaltet haben. Texte
  behalten Tabellen, Abbildungen und Bildgrößen, und Bilder stehen an ihrer
  Stelle, auch neben Text. Im dunklen Modus passen sich die Farben an, damit
  alles lesbar bleibt. Blickfang, Merksatz, Zeitstrahl und Schreibmaschine
  zeigen ihre Farben, Symbole und Schriften. Diagramme, Galerien, Lernkarten,
  Vorher-Nachher-Vergleiche und Bildkarten öffnen sich direkt in der App.
  Halbbreite Abschnitte stehen auf Tablets und im Querformat nebeneinander. Formeln sind
  gesetzt, auch ohne Netz; LTI-Inhalte und Zeichnungen auf einer Zeichenfläche öffnen
  sich weiter im Browser.
  Test: [AND-006](TESTCASES.md#and-006).
- <a id="zu-and-005-1"></a>Das Forum einer Veranstaltung öffnet sich in der App, ab Stud.IP 6.1 und
  soweit das Stud.IP es für die App freigibt: Diskussionen
  durchsuchen, lesen und beantworten, Beiträge zitieren, mit Emojis reagieren
  und melden. Personen, die du ausgeblendet hast, bleiben auch hier außen vor,
  und wer anonym geschrieben hat, bleibt auch in Zitaten anonym. Gelesene Diskussionen
  stehen offline bereit und verschwinden beim Abmelden; die Datenauskunft führt
  sie auf. Gibt das Stud.IP das Forum nicht frei oder ist es älter, führt die
  App zum Forum im Browser.
  Test: [AND-005](TESTCASES.md#and-005).
- <a id="zu-and-005-2"></a>Die Kachel „Forum“ über der Veranstaltungsliste zeigt die Diskussionen aller
  aktuellen Veranstaltungen in einer Liste, die neuesten zuerst. Sie lässt sich
  auf Diskussionen eingrenzen, in denen du geschrieben oder die du in Stud.IP
  abonniert hast.
  Test: [AND-005](TESTCASES.md#and-005).
- <a id="zu-and-005-3"></a>Forum, Forum-Kacheln und Forum-Widget erscheinen nur, wenn die Hochschule das Forum in
  app-connect eingeschaltet hat (`APP_CONNECT_FEATURE_FORUM`, ab Werk aus).
  Tests: [AND-005](TESTCASES.md#and-005), [AND-023](TESTCASES.md#and-023).
- <a id="zu-and-005-4"></a>Das Widget „Neues im Forum“ für „Aktuelles“ zeigt die drei Diskussionen mit
  den neuesten Beiträgen und markiert ungelesene. Es führt direkt in die
  Diskussion oder zu den Foren aller Veranstaltungen. Du schaltest es über
  „Widget hinzufügen“ ein.
  Test: [AND-005](TESTCASES.md#and-005).
- <a id="zu-and-002-1"></a>Stud.IP-Instanzen unter einem Pfad, etwa `https://example.org/studip/`,
  lassen sich verbinden: über den QR-Code, den Connect-Link mit dem neuen
  Parameter `path` und die Adresseingabe (`example.org/studip`). Die App fragt
  die Discovery unterhalb dieses Basispfads ab und nimmt nur Endpunkte an, die
  darunter liegen. Ein Standort wird über Host, Port und Basispfad erkannt;
  bestehende Verbindungen zur Wurzel eines Hosts behalten ihre Kennung
  ([sys-cr/app-connect#6](https://github.com/sys-cr/app-connect/issues/6)).
  Test: [AND-002](TESTCASES.md#and-002).
- Ist dein Konto für die App gesperrt oder lässt die Hochschule Konten mit
  Admin- oder Root-Rolle nicht zu, sagt die App das: nach dem Abmelden und
  schon beim Verbinden, per Code wie im Browser. Sie nennt Stud.IP im Browser
  als Weg, der offen bleibt. Bisher erschien nur ein Verbindungsfehler
  (sys-cr/app-connect#61).
- Hat die Hochschule einen Hinweis hinterlegt, etwa dass die App kein Angebot
  der Hochschule ist, zeigt die App ihn nach dem Verbinden einmal an und lässt
  ihn bestätigen. Hast du ihn schon in Stud.IP beim Erzeugen des QR-Codes
  bestätigt, fragt die App nach dem Verbinden mit diesem Code nicht noch
  einmal. Er erscheint erst wieder, wenn die Hochschule den Text ändert oder
  du alle lokalen Daten löschst (sys-cr/app-connect#66).
- <a id="zu-and-020-1"></a>Schlägt eine Anfrage wegen eines Fehlers im Stud.IP oder in der App
  endgültig fehl, zeigt die App HTTP-Status, Fehlercode und Referenz. Du
  kannst die Angaben kopieren und, wenn deine Hochschule eine Support-Adresse
  nennt, gleich eine E-Mail vorbereiten. Derselbe Fehler meldet sich höchstens
  alle 15 Minuten; Wartungspausen und Fehler, die die App selbst behebt,
  bleiben außen vor. Damit der Support den Fehler einordnen kann, sendet die
  App beim Verbinden, beim Anmelden und beim Abruf von Daten ihre
  Versionsnummer an deine Hochschule, nicht beim Laden von Dateien und Bildern
  und keine Angaben zu dir oder deinem Gerät (sys-cr/app-connect#65).
  Test: [AND-020](TESTCASES.md#and-020).
- Die Veranstaltungsliste und das Widget „Aktuelle Veranstaltung“ auf der Startseite
  zeigen das Bild, das eine Veranstaltung in Stud.IP hat. Ohne eigenes Bild
  stehen dort wie bisher die Initialen auf der Kursfarbe.
- <a id="zu-and-011-1"></a>Eine Datei öffnet zuerst eine Vorschau mit Name und Größe. Von dort öffnest
  du sie in einer anderen App, teilst sie oder sicherst sie unter „Downloads“.
  Scheitert das Laden, kannst du es gleich noch einmal versuchen.
  Test: [AND-011](TESTCASES.md#and-011).
- Ein ganzer Blubber-Chat lässt sich melden, über das Menü im Chat. Neben den
  Beiträgen steht das Profilbild der Person, soweit sie eines hat.
- <a id="zu-and-004-1"></a>„Widget hinzufügen“ auf der Startseite zeigt alle Widgets mit einem Schalter
  und setzt sie auf Wunsch auf den Standard zurück. Beim Anordnen ziehst du die
  Widgets an ihren Platz; mit TalkBack verschiebst du sie nach oben oder unten.
  Test: [AND-004](TESTCASES.md#and-004).
- <a id="zu-and-021-1"></a>Echtheitsnachweis der App: Verlangt eine Hochschule den App-Nachweis von
  app-connect, weist die App beim Verbinden per QR-Code und im Browser mit Key
  Attestation nach, dass sie die Stud.App von Google Play ist, und unterschreibt
  jede Erneuerung ihres Zugangs mit diesem Schlüssel. Der Schlüssel liegt im
  Android Keystore und wird beim Abmelden gelöscht. Bei der Anmeldung im Browser
  nennt die App ihr Gerät gleich beim Code-Tausch. Hochschulen ohne den Nachweis
  merken davon nichts. Lehnt eine Hochschule die App ab, sagt die App, ob sie
  aktualisiert werden muss oder sich nicht ausweisen kann. Hinweis „Schutz vor
  nachgebauten Apps“ in der Anleitung und Absatz in der Datenschutzerklärung.
  Test: [AND-021](TESTCASES.md#and-021).

### Geändert

- <a id="zu-and-012-1"></a>Die Einstellungen beginnen mit den Seiten für Erscheinungsbild, Mitteilungen,
  Privatsphäre und Sprache; der Schnellzugriff folgt darunter. Er zeigt zuerst
  die Kacheln deiner Hochschule, etwa Campus-Management, Bibliothek und Support,
  dann Hilfe, Support und die neue Kachel zur Website von Stud.App.
  Test: [AND-012](TESTCASES.md#and-012).
- Der Abgleich der Ankündigungen prüft mit einer einzigen Anfrage, ob das
  Stud.IP nur Änderungen liefern kann, statt mit einer je Veranstaltung. Das
  spart dem Server viele abgelehnte Anfragen.
- <a id="zu-and-012-2"></a>Der Link zur Website unter „Über“ teilt der Seite mit, dass der Aufruf aus
  der App kommt, und bei englischer App-Sprache auch die Sprache. Die Website
  zeigt dann einen freiwilligen Spendenaufruf. Angaben zu dir oder deinem
  Gerät enthält der Link nicht.
  Test: [AND-012](TESTCASES.md#and-012).
- Die App ist neu gestaltet und folgt in Aufbau, Abständen und Texten der
  iOS-App: Startseite, Anmeldung, Veranstaltungen und Katalog, Dateien,
  Nachrichten, Ankündigungen, Blubber, Termine und Stundenplan, Courseware sowie
  die Einstellungen. Lade-, Leer- und Fehlerzustände sagen überall, was gerade
  geschieht und was du tun kannst.
- <a id="zu-and-001-2"></a>Beim Verbinden stehen Fehler direkt über dem Knopf statt in einem Dialog. Ist
  ein Code abgelaufen, führt der Knopf zur Anmeldung im Browser. Fehlt dem
  QR-Scanner die Kamera, sagt er das; hast du den Zugriff abgelehnt, führt ein
  Knopf zu den Einstellungen der App.
  Test: [AND-001](TESTCASES.md#and-001).
- Die Dateien sind nach Veranstaltung gruppiert, die Veranstaltung mit der
  neuesten Datei steht oben. Die Suche findet Dateien auch nach ihrem Namen.
- <a id="zu-and-007-2"></a>Die Nachrichtensuche findet auch Text in den Nachrichten. Neue Nachrichten,
  Antworten und Weiterleitungen schreibst du im selben Formular; zum Senden
  braucht es jetzt auch einen Betreff.
  Test: [AND-007](TESTCASES.md#and-007).
- <a id="zu-and-007-1"></a>Die Suche in den Veranstaltungen findet neben Titel und Nummer auch das
  Semester und die Lehrenden. Deren Namen fragt die App erst beim Suchen ab und
  speichert sie nicht auf dem Gerät.
  Test: [AND-007](TESTCASES.md#and-007).
- <a id="zu-and-010-1"></a>Die Terminliste zeigt alle kommenden Termine, den nächsten zuerst.
  Test: [AND-010](TESTCASES.md#and-010).
- Ausgeblendete Personen haben in den Einstellungen eine eigene Seite.

### Entfernt

- Der Schalter für die Einträge in der Gerätesuche. Die App legt dort nichts mehr
  ab und löscht, was frühere Fassungen angelegt haben.

### Behoben

- <a id="zu-and-015-1"></a>Einstellungen: Nimmst du Stud.App die Erlaubnis für Mitteilungen in den
  Android-Einstellungen, stehen die Schalter in der App auf „aus“ und sagen, warum.
  Bisher zeigten sie weiter „an“, obwohl nichts mehr ankam. Erlaubst du
  Mitteilungen wieder, gilt deine frühere Wahl.
  Test: [AND-015](TESTCASES.md#and-015).
- Die Mensa-Karte auf dem Startbildschirm folgt einem Wechsel der
  App-Sprache sofort.
- <a id="zu-and-019-1"></a>Entfernst du dein Gerät in Stud.IP unter „Stud.App Verbindung“, erkennt die
  App das bei der nächsten Verbindung zu deiner Hochschule, löscht deren Daten
  auf dem Telefon und sagt es dir. Bisher blieben die Daten auf dem Gerät und
  der Hinweis fehlte.
  Test: [AND-019](TESTCASES.md#and-019).
- Lässt sich ein Blubber-Beitrag nicht einreihen oder eine Änderung nicht
  speichern, bleibt dein Text im Eingabefeld stehen und die App sagt es dir.
- Beim Verbinden verdeckt die Tastatur das Adressfeld nicht mehr, und während
  der Anmeldung im Browser lässt sich dahinter nichts mehr antippen.
- <a id="zu-and-001-1"></a>Nach dem Anmelden füllt sich die Kachel „Neuste Dateien“ auf der Startseite
  von selbst, nicht erst nach dem Öffnen des Dateibereichs. Bis dahin steht
  dort, dass die Dateien geladen werden.
  Test: [AND-001](TESTCASES.md#and-001).
- <a id="zu-and-011-2"></a>Das Scannen eines Dokuments fragt nach der Kameraberechtigung, statt die App
  abstürzen zu lassen, und führt nach einer Ablehnung zu den Einstellungen.
  Lässt sich eine Seite nicht lesen, entsteht kein unvollständiges PDF, und
  die Fotos bleiben erhalten.
  Test: [AND-011](TESTCASES.md#and-011).
- <a id="zu-and-008-1"></a>Ging nur die Antwort des Servers verloren, sendet die App eine
  Blubber-Nachricht nicht noch einmal. Das gilt auch für die erste Nachricht
  eines neuen Chats, und ein zweiter Versuch legt keinen zweiten Chat an, auch
  wenn du die App zwischendurch beendet hast: Ein angefangener Chat steht
  wieder im Formular und lässt sich fortsetzen oder verwerfen. Seine Nachricht
  lässt sich nur noch ändern, solange sie den Server sicher nicht erreicht hat.
  Kann es den Chat in Stud.IP schon geben, sagt dir die App vor dem Verwerfen,
  dass er dort bleibt. Ist er fertig, beginnt der nächste mit einem leeren Formular.
  Test: [AND-008](TESTCASES.md#and-008).
- Eine unterbrochene Erneuerung der Anmeldung meldet dich nicht mehr ab.
- Scheitert ein neuer Verbindungsversuch, bleibt der Echtheitsnachweis der
  bestehenden Verbindung erhalten, auch wenn zwei Versuche sich überschneiden.
- Kann dein Gerät den Echtheitsnachweis gerade nicht erstellen, bleibst du
  angemeldet, und die App versucht es später noch einmal.
- <a id="zu-and-003-2"></a>Eine abgebrochene, abgelehnte oder ersetzte Anmeldung endet auch beim Server,
  wo das Stud.IP das anbietet, auch wenn du die App mittendrin beendet hast.
  Tests: [AND-003](TESTCASES.md#and-003), [AND-022](TESTCASES.md#and-022).
- <a id="zu-and-003-3"></a>Das Abmelden gelingt auch, während die App gerade ihre Anmeldung erneuert, und
  beendet dann die neue Anmeldung ebenfalls beim Server.
  Test: [AND-003](TESTCASES.md#and-003).
- <a id="zu-and-003-1"></a>Nach dem Abmelden landen keine verspäteten Antworten mehr auf dem Gerät, etwa
  der Speiseplan oder die Angaben zu deiner Hochschule.
  Test: [AND-003](TESTCASES.md#and-003).
- Ist die gespeicherte Anmeldung beschädigt, startet die App abgemeldet und
  löscht die Daten auf dem Gerät, statt bei jedem Start abzustürzen.
- Ist der Dateibereich einer Veranstaltung abgeschaltet, meldet die Dateiübersicht
  keinen Ladefehler mehr.
- <a id="zu-and-009-2"></a>Bricht eine lange Liste vorzeitig ab, löscht die App die fehlenden Einträge
  nicht mehr vom Gerät.
  Test: [AND-009](TESTCASES.md#and-009).
- <a id="zu-and-013-1"></a>Entwürfe von Nachrichten und Ankündigungen und die Stelle in Terminen und
  Courseware bleiben erhalten, wenn du das Gerät drehst.
  Test: [AND-013](TESTCASES.md#and-013).
- Drehst du das Gerät, während eine Rundmail oder Ankündigung gesendet wird,
  schließt sich das Formular danach mit einer Bestätigung. Bisher blieb es offen
  und lud dazu ein, noch einmal zu senden.
- <a id="zu-and-009-1"></a>Konnten Termine, Nachrichten, Dateien, Ankündigungen oder Chats nicht
  geladen werden, sagt die App das und bietet einen neuen Versuch an, statt
  eine leere Liste zu zeigen. Nach einem Start ohne Netz lädt sie Fehlendes
  nach.
  Test: [AND-009](TESTCASES.md#and-009).
- Weiterleiten lässt sich eine Nachricht erst, wenn ihr Text geladen ist.
- Ein Verbindungscode wird nur an das Stud.IP gesendet, für das er ausgestellt
  wurde.
- Externe Links gelten auch bei Endungen wie `ac.at` nur dann als Angebot
  deiner Hochschule, wenn sie wirklich zu ihr gehören.
- Blubber fragt nur nach Neuem, solange der Chat sichtbar ist, und springt
  beim Öffnen zur richtigen Nachricht.
- <a id="zu-and-004-2"></a>Verschobene Widgets auf der Startseite behalten ihren Platz. Verschwindet
  beim Zurücksetzen die Chat-Kachel, fragt die App vorher nach, weil sie die
  gespeicherten Chats löscht.
  Test: [AND-004](TESTCASES.md#and-004).
- Die Mensa-Kachel öffnet sich mit deiner bevorzugten Mensa und wechselt um
  Mitternacht zum neuen Tag.
- Das Widget mit dem nächsten Termin übernimmt neue Daten sofort. Die
  Dateiauswahl von Android erfährt vom An- und Abmelden.
- <a id="zu-and-014-1"></a>TalkBack kann den Zurück-Knopf und die Farbkarten auslösen.
  Test: [AND-014](TESTCASES.md#and-014).
- Antwortet der Schlüsselspeicher des Geräts gerade nicht, bleibst du
  angemeldet, und deine Daten bleiben auf dem Gerät. Bisher galt die Anmeldung
  dann als verloren.
- <a id="zu-and-021-2"></a>Geht die Uhr deines Geräts falsch, beendet das deine Anmeldung nicht mehr,
  wenn die Hochschule die Echtheit der App prüft.
  Test: [AND-021](TESTCASES.md#and-021).
- Scheitert nach einem Verbindungscode das Speichern auf dem Gerät, sagt die App
  das und lässt dich weitermachen, statt abzustürzen.
- Das Vorlesungsverzeichnis bietet das aktuelle Semester auch an, wenn dein
  Stud.IP mehr als 30 Semester führt.
- Konnte die App beim Start die Semester nicht laden, bleiben die
  Veranstaltungslisten der einzelnen Semester erhalten.
- Deine persönlichen Dateien zeigen Unterordner nur noch in ihrem Ordner, nicht
  zusätzlich auf der obersten Ebene.
- <a id="zu-and-008-2"></a>Wartet eine Blubber-Nachricht auf einen neuen Versuch, warten auch die
  späteren desselben Chats. Sie kommen in der Reihenfolge an, in der du sie
  geschrieben hast.
  Test: [AND-008](TESTCASES.md#and-008).
- Ein Chat, zu dem du in Stud.IP nicht mehr gehörst, verschwindet mitsamt seinen
  Nachrichten vom Gerät.
- Blubber erkennt dich auch ohne Netz: Eigene Nachrichten stehen auf der
  richtigen Seite, und du kannst dich nicht mehr selbst ausblenden. „Chat
  verlassen“ und Einladen wirken bei doppeltem Tippen nur einmal.
- <a id="zu-and-008-3"></a>Wartende Blubber-Nachrichten gehen auch dann hinaus, wenn kein Chat offen ist:
  nach dem Start, nach dem Zurückkehren in die App und solange sie offen ist.
  Eine Nachricht verlässt das Gerät nur unter dem Namen der Person, die sie
  geschrieben hat.
  Test: [AND-008](TESTCASES.md#and-008).
- Tippen auf ein Bild in einer Blubber-Nachricht öffnet nur noch Webadressen.
  Eine Nachricht kann darüber keine andere App mehr starten.
- Unter „Ausgeblendete Personen“ steht das richtige Datum statt eines Tages im
  Januar 1970.
- <a id="zu-and-006-2"></a>Sehr große oder sehr hohe Bilder in Courseware bringen die App nicht mehr zum
  Absturz. Eine Galerie als Raster zeigt höchstens 60 Bilder und führt für die
  übrigen in den Browser.
  Test: [AND-006](TESTCASES.md#and-006).
- <a id="zu-and-006-3"></a>Courseware zeigt nach dem erneuten Öffnen den aktuellen Stand und gibt beim
  Schließen den Speicher der Bilder frei. Die Liste der Lerneinheiten lässt
  sich durch Herunterziehen neu laden.
  Test: [AND-006](TESTCASES.md#and-006).
- Wer eine eigene Blubber-Nachricht löscht, während sie im Eingabefeld geändert
  wird, beendet damit auch das Ändern.
- Beendet das System die App während eines Downloads, sagt die Mitteilung nach
  dem nächsten Start, dass die Datei nicht geladen werden konnte, statt für
  immer zu laden. Die unfertige Datei wird gelöscht.
- <a id="zu-and-016-1"></a>Bleibt beim Senden einer Nachricht, einer Rundmail oder einer Ankündigung die
  Antwort von Stud.IP aus, sagt die App, dass der Text vielleicht trotzdem
  angekommen ist. Beim nächsten Versuch sieht sie zuerst in deinen gesendeten
  Nachrichten oder in den Ankündigungen nach und sendet ihn nicht doppelt, wenn
  er dort steht.
  Test: [AND-016](TESTCASES.md#and-016).
- Bricht die Verbindung nach dem Hochladen einer Datei ab, erscheint die Datei
  trotzdem in ihrem Ordner, wenn sie angekommen ist.
- Solange du eine Nachricht, eine Rundmail oder eine Ankündigung schreibst, ist
  die Leiste mit den Reitern ausgeblendet. Ein Tipp auf einen Reiter verwirft
  den Entwurf deshalb nicht mehr. Ein doppelter Tipp auf „Senden“ schickt eine
  Rundmail oder Ankündigung nur einmal ab.
- Eine Anmeldung wird ganz oder gar nicht gespeichert, auch wenn der Speicher
  voll ist oder die App dabei endet. Bisher konnte eine halbe übrig bleiben, die
  sich nicht erneuern ließ. Beim Abmelden verschwindet der Schlüssel deines
  Kalenders sofort vom Gerät.
- Antwortet statt Stud.IP etwas anderes im Netz, etwa eine Wartungsseite,
  löscht die App keine gespeicherten Einträge mehr. Ein einzelner ungewöhnlicher
  Wert in einer Antwort bringt sie nicht mehr zum Absturz.
- Verlangt die Hochschule den Echtheitsnachweis und fehlt er bei der Anmeldung
  im Browser, sagt die App das, statt zu einem neuen Versuch zu raten.
- Eine Blubber-Nachricht, die du verwirfst, während sie gesendet wird, taucht
  nicht wieder auf. Verlässt du den Chat, bevor das Ändern oder Löschen einer
  Nachricht beantwortet ist, zeigt die App wieder den Stand auf dem Server.
- Wer die Chat-Kachel entfernt, während ein neuer Chat angelegt wird, bekommt
  ihn nicht mehr zum Fortsetzen angeboten.
- Wird eine Antwort im Forum gesendet, ohne dass der Server antwortet, merkt sich
  die App das auch nach dem Verlassen des Themas: Beim nächsten Senden schaut sie
  erst nach, statt doppelt zu posten.
- Eine gelesene Nachricht bleibt gelesen, auch wenn gerade keine Verbindung
  bestand. Die App meldet es dem Server beim nächsten Abgleich.
- Benachrichtigungen über Neues verpassen nichts mehr, wenn die Uhr des Geräts
  falsch geht.
- Der Datenexport nennt nun auch abgelaufene Ankündigungen, was du gelesen hast,
  geöffnete Dateien, die es nicht mehr gibt, deine Rollen und die Anordnung der
  Veranstaltungsseiten. Was er weglässt, steht mit Begründung dabei.
- Lässt sich die Kamera nicht starten, etwa weil sie gesperrt ist, sagt die App
  das beim Scannen des QR-Codes, statt abzustürzen.
- Brichst du in der Dateien-App das Öffnen einer Datei ab, endet auch das
  Herunterladen.
- Unter **Einstellungen → Lizenz** stehen nun auch die Lizenztexte der
  verwendeten Komponenten, und die Liste der Komponenten ist vollständig.
- Uhrzeiten folgen der Einstellung deines Geräts für die 12- oder
  24-Stunden-Anzeige, unabhängig von der Sprache.
- <a id="zu-and-014-2"></a>TalkBack nennt Suchfelder und das Eingabefeld im Chat auch dann beim Namen,
  wenn schon Text darin steht, sagt bei der Auswahl von Personen, wer gewählt
  ist, und liest den Fortschritt beim Markieren vieler Nachrichten vor. Eine
  Haken-Markierung zeigt die Auswahl nun auch sichtbar.
  Test: [AND-014](TESTCASES.md#and-014).
- Schaltest du Animationen ab oder kontrastreichen Text ein, folgt die App
  sofort. Kürzel auf den Kursfarben bleiben bei großer Schrift in ihrem Feld,
  und lange Titel von Ankündigungen stehen ganz da.
- Knöpfe bleiben farbig und zeigen den Fortschritt, solange sie arbeiten, und
  die Suchtaste der Tastatur schließt die Tastatur.
- Hat eine Hochschule Schwarz, Weiß oder Grau als Farbe hinterlegt, bleiben die
  Kursfarben unterscheidbar. Quelltext-Beispiele in Courseware sehen im dunklen
  Modus aus wie im hellen.
- Tippst du noch einmal auf den Stern in der Mensa-Kachel, nimmst du den
  Favoriten zurück.
- „Widget hinzufügen“ bietet Chats nur an, wenn deine Hochschule Blubber
  anbietet, und „Hilfe & Anleitungen“ zeigt nur, was es bei ihr gibt. Schaltet
  sie das Forum ab, schließt sich eine offene Forumseite.
- Lässt sich kein Browser öffnen, sagt die App das. Ein doppelter Tipp auf „In
  Stud.IP öffnen“ öffnet nur noch einen Tab.
- Vor „Hochschule wechseln“ sagt die App nun, dass sie dabei alle lokalen Daten
  dieser Hochschule löscht.
- Dateien: Findet die Suche nichts, steht dort „Keine Treffer“ statt „Noch keine
  Dateien“. „Meine Dateien“ bleibt erreichbar, wenn die Dateien deiner
  Veranstaltungen nicht laden, und ein fehlgeschlagenes Aktualisieren sagt die
  App.
- <a id="zu-and-011-3"></a>Dateien: Scheitert ein Hochladen oder eine Vorschau, nennt die App die
  möglichen Gründe statt immer einen Netzwerkfehler. Die Fortschrittsanzeige
  bleibt, bis die letzte von zwei Dateien hochgeladen ist.
  Test: [AND-011](TESTCASES.md#and-011).
- <a id="zu-and-013-2"></a>Drehst du das Gerät, bleiben die Dateivorschau, der erkannte Text eines Scans
  und ausgeklappte Abschnitte in Courseware offen. Courseware öffnet die zuletzt
  gelesene Seite wieder, wenn Android die App zwischendurch beendet hat.
  Test: [AND-013](TESTCASES.md#and-013).
- Kopien, die zum Ansehen einer Datei oder beim Scannen entstehen, löscht die
  App nach spätestens einem Tag beim nächsten Start.
- Den Vorher-nachher-Vergleich in Courseware kannst du nun auch mit TalkBack
  verschieben.
- <a id="zu-and-018-1"></a>Kalender-Abo: Nimmt keine App auf dem Gerät Abos an, sagt die App das, statt
  eine leere Auswahl zu öffnen. Vor dem Zurücksetzen des Schlüssels fragt sie
  nach und bestätigt es danach.
  Test: [AND-018](TESTCASES.md#and-018).
- <a id="zu-and-010-2"></a>Der gedruckte und als PDF gesicherte Stundenplan hat die Farben deiner
  Veranstaltungen vom Bildschirm und nennt Zeit und Raum. TalkBack liest bei
  jedem Block Wochentag, Zeit und Raum vor.
  Test: [AND-010](TESTCASES.md#and-010).
- Ist der Speicher voll, beendet eine geänderte Einstellung die App nicht mehr.
- Ankündigungen schreiben: Die App zeigt das Enddatum in jeder Zeitzone richtig
  an und nennt auch bei neuen Ankündigungen die 30 Tage, die ohne Datum gelten.
- Die Teilnehmerliste als CSV zeigt Umlaute in Tabellenprogrammen richtig und
  nennt Spalten und Rollen in deiner Sprache. Eine früher geteilte Liste wird
  dabei nicht mehr überschrieben.
- Veranstaltungen und Termine sagen, wenn das Aktualisieren fehlschlägt. „Erneut
  versuchen“ hilft auch, wenn der Speicher der App kurz nicht lesbar war.
- <a id="zu-and-013-3"></a>Drehst du das Gerät, bleiben Suchtexte, ausgeklappte Listen und offene
  Rückfragen erhalten.
  Test: [AND-013](TESTCASES.md#and-013).
- Löschst du zwei Ankündigungen kurz nacheinander, geht die zweite nicht mehr
  verloren.
- Meldungen: Gibt es keine Mail-App, nennt Stud.App die Adresse und kopiert sie
  auf Wunsch. Geht eine Meldung an den Support von Stud.App, steht deine
  Hochschule in der E-Mail.
- <a id="zu-and-017-1"></a>Chat: Ein angefangener Text bleibt erhalten, wenn du dazwischen eine Nachricht
  bearbeitest oder Android die App im Hintergrund beendet. Ausgeblendete
  Personen erscheinen nicht mehr in der Suche im Kanal.
  Test: [AND-017](TESTCASES.md#and-017).
- Chat: Ein Kanal, den du über einen Link öffnest, zeigt Namen und Eingabefeld
  auch beim ersten Mal. Ein wieder freigegebener Kanal öffnet sich ohne
  Neustart. Lassen sich die Teilnehmenden nicht laden, sagt die App das.
- Nachrichten: Eigene Nachrichten bieten keine Antwort an dich selbst mehr an,
  und die Mehrfachauswahl nennt die Zahl der markierten Nachrichten.
- TalkBack nennt bei Nachrichten auch die Zeit, beim Entfernen von
  Empfänger:innen den Namen und beim langen Tippen im Chat, was es öffnet. Die
  Kreuze an den Namen sind leichter zu treffen.
- Einstellungen › Privatsphäre nennt beide Zwecke der Kamera, und die Hilfe zur
  Kursseite verwendet die Namen, die im Menü stehen.

<a id="v1.0.3"></a>

## [1.0.3] – 2026-11-08

### Geändert

- Die Abschnittsüberschriften sind wie auf iOS gesetzt: fett in der
  Nebentextfarbe, der Pfeil am Zeilenende, mit Abstand zum Block darunter.
  Auf „Aktuelles“ beginnt die Übersicht mit Luft unter dem Kopf, und der
  Blubber-Block hat eine Überschrift wie jeder andere Block.
- Nennt die Hochschule keine Support-Adresse, gehen Meldungen von Inhalten an
  support@studapp2.de; bisher fehlte die Aktion dann. Die vorbereitete E-Mail
  enthält nur Art und Kennungen des Inhalts und die Uhrzeit, keine Inhalte und
  keine Namen; du schickst sie selbst ab. Der Datenschutztext nennt, welche
  E-Mails den Herausgeber erreichen: die, die du selbst an
  support@studapp2.de schickst.

### Behoben

- Profilbilder füllen den Kreis auch dann, wenn das hochgeladene Bild klein
  ist.
- Auf diesem Gerät ausgeblendete Personen tauchen nicht mehr in Vorschauen und
  Zählern auf: weder in der Blubber-Liste noch auf der Chat-Karte der
  Veranstaltung oder der Kachel auf „Aktuelles“. Ihre ungelesenen Nachrichten
  zählen auf „Aktuelles“ und am Nachrichten-Tab nicht mit.
- Lange Courseware-Texte und Ankündigungen mit ungewöhnlichem HTML lassen die
  App nicht mehr stocken, und die Suche in den Ankündigungen reagiert
  schneller.
- Das Widget mit der nächsten Sitzung zeichnet sich nach jeder
  Aktualisierung, nach dem Anmelden und Abmelden und zum Ende der gezeigten
  Sitzung neu, statt eine vergangene Sitzung stehen zu lassen. Klappt das Lesen
  einmal nicht, bleibt der zuletzt gezeigte Stand stehen.
- Mitteilungen über Neues melden nur frische Einträge anderer Personen: Nach
  dem Wiedereinschalten von Mitteilungen oder Hintergrundaktualisierung kommt
  kein Rückstau, und eigene Aktivitäten sowie die ausgeblendeter Personen
  bleiben außen vor.
- Bilder in Courseware-Texten, die Stud.IP relativ zur Hochschuladresse
  einbindet (etwa im Courseware-Tutorial), erscheinen wieder, statt als
  externes Bild mit ihrer Adresse als Text. Wiederholt der Alternativtext nur
  die Adresse, steht der Dateiname an seiner Stelle.
- Verlinkt ein Courseware-Text eine Datei der Hochschule, steht vor dem Link
  das Dateisymbol wie im Dateibereich, und die Datei öffnet sich in der App
  wie bei einem Download-Block statt im Browser.
- Steht in einem Courseware-Text ein Bild per Tabelle neben seinem Text (etwa
  im Courseware-Tutorial), stehen Bild und Text jetzt untereinander in voller
  Breite, das Bild an seiner Stelle statt am Ende des Blocks.

<a id="v1.0.2"></a>

## [1.0.2] – 2026-11-07

### Hinzugefügt

- Hat eine Stud.IP-Adresse noch keine nutzbare Stud.App-Verbindung, sagt die
  App das freundlich und bietet „Anbindung wünschen“ an: eine vorbereitete
  E-Mail an den Stud.App-Support mit der Adresse. Erst beim Senden verlässt
  etwas das Gerät.

### Geändert

- Die Tableiste schwebt wie auf iOS als Kapsel über dem Inhalt, der unter ihr
  weiterläuft. Der aktive Tab liegt auf einer eigenen Kapsel in der
  Akzentfarbe; bei geöffneter Tastatur weicht die Leiste aus.
- Die Kopfzeile ist kompakt wie auf iOS: Der Titel steht in der Mitte, und der
  doppelte Abstand zur Statusleiste ist weg.
- *Einstellungen › Über* enthält die vollständigen rechtlichen Hinweise: Autor
  und Copyright, die Lizenz mit den Zusatzbedingungen, das Recht zur
  Weitergabe und den Ausschluss der Gewährleistung. Die Zusatzbedingungen nach
  Abschnitt 7 verlangen nur noch, dass diese Hinweise die Nennung des Autors
  und den Lizenzhinweis behalten; Wortlaut und Ort sind frei.

### Behoben

- Die randlose Darstellung kommt ohne die unter Android 15 veralteten
  Fenster-Aufrufe aus. Die Symbole der System-Leisten folgen dem in der App
  gewählten hellen oder dunklen Modus.

<a id="v1.0.1"></a>

## [1.0.1] – 2026-11-05

### Hinzugefügt

- Farbschema „Stud.IP“ im klassischen Blau der Stud.IP-Weboberfläche.

### Behoben

- Bei den nächsten Terminen auf „Aktuelles“, im Ablaufplan und im Terminplan
  einer Veranstaltung steht der Farbbalken in jeder Zeile an derselben Stelle.

<a id="v1.0.0"></a>

## [1.0.0] – 2026-11-02

### Hinzugefügt

- Erste Version von Stud.App für Android: Veranstaltungen, Termine, Dateien,
  Ankündigungen, Nachrichten und Blubber aus dem Stud.IP deiner Hochschule.
  Welche Funktionen erscheinen, legt die Hochschule über ihr
  `app-connect`-Plugin fest.
- Die App mit einer Stud.IP-Instanz verbinden, die `app-connect` hat: den
  QR-Code aus *Profil › Einstellungen › Stud.App Verbindung* scannen (Kopplung
  ohne zweite Anmeldung), einen Verbinden-Link öffnen oder die Adresse
  eintippen und sich im Browser anmelden. Die App prüft die Discovery der
  Instanz und lässt Name und Host erst bestätigen; danach steht das Gerät in
  der Geräteliste der Instanz.
- Die Anmeldung läuft im Browser bei der Hochschule (OAuth 2.0 mit PKCE): Die
  App sieht das Passwort nie. Tokens und iCal-Schlüssel werden mit AES-GCM
  unter einem nicht exportierbaren Schlüssel des Android Keystore versiegelt.
- Die App sagt Bescheid, wenn das Gerät in Stud.IP entfernt wurde, löscht die
  Daten des Standorts und bietet an, sich neu zu verbinden.
- Fünf Tabs: Aktuelles, Termine, Dateien, Nachrichten und Veranstaltungen.
- Der erste Tab **Aktuelles**: Das Profilbild öffnet die Einstellungen, die
  nächste stattfindende Sitzung steht mit Beginn und Raum vorn, angepinnte
  Veranstaltungen sind Kacheln in ihrer Farbe, und Ankündigungen, Nachrichten,
  Dateien, Mensa und der Chat sind Kacheln deiner Wahl.
- Veranstaltungen je Semester mit Kursfarben, Teilnehmenden und Suche; das
  Vorlesungsverzeichnis durchsucht das Angebot des Standorts.
- Die Kursseite beginnt mit einem Kopf in der Kursfarbe und der nächsten
  Sitzung, danach folgen der Ablaufplan und Kacheln für Lehrende,
  Teilnehmende (für Lehrende), Dateien und Ankündigungen.
- Anmelden geht über Stud.IP, und die App verfolgt die Anmeldung: Warteliste
  und Losverfahren können Tage dauern; sie meldet sich, wenn der Platz da
  ist.
- Die Courseware einer Veranstaltung lesen: Eine Karte auf der Kursseite
  (wenn der Standort `courseware` meldet) öffnet die Lerneinheiten, das
  Inhaltsverzeichnis und die Seiten mit Text, Bildern, Links, Dokumenten, Ton
  und Video. Gesperrte Seiten bleiben gesperrt; was die App nicht darstellt,
  öffnet genau diese Seite im Browser. Über die Sitzung hinaus wird nichts
  gespeichert.
- Lehrende und Tutorinnen bearbeiten und löschen die Ankündigungen ihrer
  Veranstaltungen: „Bearbeiten“ öffnet den Editor mit Titel, Text und
  Enddatum, „Löschen“ fragt vorher nach. Zu finden im Ankündigungsdetail der
  Veranstaltung und des Ankündigungs-Tabs; über jede Anfrage entscheidet
  Stud.IP, eine Ablehnung wird angezeigt.
- „Alle als gelesen markieren“ in den Ankündigungen betrifft die ungelesenen
  Ankündigungen der angezeigten, durch die Suche eingegrenzten Liste. Im
  Auswahlmodus ohne Auswahl tut die Aktion dasselbe.
- Farbschemata unter Einstellungen › Erscheinungsbild: das eigene des
  Standorts (aus der Akzentfarbe seiner Discovery), Aurora und acht weitere,
  alle nach denselben Kontrastregeln abgeleitet. Die Wahl bleibt nach dem
  Abmelden auf dem Gerät.
- Die Farben der Veranstaltungen folgen der Farbgruppe aus Stud.IP; Gruppe 0
  ist eine eigene Farbe. Eine Veranstaltung kann auf diesem Gerät jeden der
  neun Töne des Schemas annehmen, über das Menü der Kursseite oder durch
  langes Tippen in der Veranstaltungsliste oder im Stundenplan.
- Termine als Liste und als Wochenplan eines Semesters, mit Thema und Raum;
  über das Menü lässt sich der Plan als PDF sichern oder drucken.
- Kalender-Abo: Die App übergibt deine Termine an den Kalender des Geräts;
  den persönlichen Schlüssel holt sie beim Standort ab, wenn dessen
  app-connect das anbietet. Das Abo läuft nach dem Abmelden weiter, und der
  Schlüssel lässt sich zurücksetzen.
- Ausgefallene Sitzungen tragen in Listen und im Termindetail den Hinweis
  „Fällt aus“ und zählen nie als nächste Sitzung; das Widget überspringt sie.
- Meldet die Discovery des Standorts die Funktion `eventPlaces`, öffnet der
  Raum der nächsten Sitzung auf der Kursseite und im Termindetail die Karte
  oder den Raumfinder des Standorts.
- Erinnerungen vor Terminen (10 Minuten, 30 Minuten oder 1 Stunde), auf dem
  Gerät für die nächsten zwei Wochen geplant; der Sperrbildschirm nennt keine
  Veranstaltung. Das Abmelden nimmt sie zurück.
- Die Dateien der Veranstaltungen als Ordner, mit Details und Vorschau,
  Download, Teilen und Upload; zuletzt geöffnete Dateien stehen in Aktuelles.
- Dokumentenscanner: fotografieren, weitere Seiten sammeln, als PDF
  hochladen. Die Texterkennung läuft auf dem Gerät.
- Einbindung in die Dateiverwaltung: Die Ordner der Veranstaltungen erscheinen
  dort als eigener Anbieter.
- Die Nachrichten des Stud.IP-Postfachs lesen, nach ungelesenen filtern, als
  gelesen markieren, schreiben und versenden.
- Der Blubber-Chat, freiwillig über die Kachel „Blubber-Chats“ eingeblendet:
  Stream, Direktchats und die Chats der Veranstaltungen, schreiben, eigene
  Nachrichten bearbeiten, suchen und Bilder ansehen. Erst mit der Kachel holt
  die App überhaupt Chat-Daten.
- Der Mensa-Speiseplan über OpenMensa, mit einer Mensa als Favorit, und die
  Links der Hochschule, wenn ihr app-connect sie meldet.
- Ein Widget für den Startbildschirm mit der nächsten Sitzung.
- Aktualisierung im Hintergrund mit Mitteilungen über Neues: Die Mitteilung
  nennt die Veranstaltungen (eine beim Namen, zwei oder drei als Aufzählung,
  mehr als Anzahl). Die Namen kommen aus dem Veranstaltungsspeicher des
  Geräts, nie aus den Einträgen selbst; auf dem gesperrten Bildschirm stehen
  nur die Zahlen.
- Die Einstellungen sind in Seiten gegliedert (Erscheinungsbild, Mitteilungen
  & Aktualisierung, Privatsphäre, Sprache), unterhalb von Profilkarte und
  Schnellzugriff.
- Die Profilkarte in den Einstellungen zeigt sofort das auf dem Gerät
  gespeicherte Profil und danach das vom Server; ohne Netz bleibt das
  gespeicherte stehen statt eines Fehlers. Es wird beim Abmelden gelöscht, und
  der Datenexport greift ohne Netz darauf zurück.
- Einstellungen › Privatsphäre: ein Schalter für die Einträge in der
  Gerätesuche und der Stand der Berechtigungen für Mitteilungen und Kamera.
- Die Sprache der App: wie das Gerät, Deutsch, Englisch oder wie im
  Stud.IP-Profil.
- Datenexport als JSON und als PDF mit Deckblatt (Erstellungsdatum,
  Hochschule, die Zahl der Einträge je Abschnitt und das, was nicht im Export
  steht und warum), dann die Abschnitte Profil, Veranstaltungen, Nachrichten,
  geöffnete Dateien, Chats und App-Einstellungen, gefolgt von dem, was nur die
  Android-App speichert, mit Seitenzahlen „x / y“. Er zeigt nur, was auch der
  JSON-Export enthält; lange Texte bleiben im JSON. Dazu „Alle lokalen Daten
  löschen“.
- Keine Käufe, keine Werbung, keine Tracking- oder Analysebibliotheken; die
  App erhebt keine Nutzungsdaten. Die Datenschutzseite endet mit einem Link
  auf die Datenschutzerklärung (die der App und, wo der Standort eine nennt,
  die der Hochschule).
- Barrierefreiheit nach WCAG 2.2 AA: TalkBack, große Schrift, erhöhter
  Kontrast, reduzierte Bewegung und ein zusätzlicher barrierearmer Modus.
- Eine Hilfe-Übersicht listet alle Hilfethemen der App; Einstellungen › Hilfe
  & Anleitungen erklärt zusätzlich die Kursseite sowie Profil und
  Einstellungen.
- Einstellungen › Über nennt den Autor, verweist auf das Quellcode-Repository
  und öffnet die mitgelieferten Lizenztexte (GPL-3.0, die Zusatzbedingungen
  nach Abschnitt 7 in `SUPPLEMENTAL-TERMS.txt`, die Store-Erlaubnis).
- Lizenz: GPL-3.0-or-later mit Zusatzbedingungen nach Abschnitt 7
  (`SUPPLEMENTAL-TERMS.txt`): Die rechtlichen Hinweise behalten „Stud.App von
  Bodo Steffen“ und den Lizenzhinweis; Ort und Gestaltung sind frei, geänderte
  Fassungen werden gekennzeichnet. Einstellungen › Über nennt Copyright,
  Weitergaberecht und Gewährleistungsausschluss.

## English

All notable changes to this project are documented in this file. The format is
based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the
project follows [Semantic Versioning](https://semver.org/).

<a id="v1.1.0-en"></a>

### [1.1.0] – 2026-12-28

To try it out: [test cases for 1.1.0](TESTCASES.md#v1.1.0-en)

#### Added

- <a id="zu-and-006-1-en"></a>Courseware appears as its authors designed it. Texts keep their tables,
  figures and picture sizes, and pictures stay in place, also next to text.
  In dark mode the colours adapt so that everything stays readable. Eye
  catchers, key points, timelines and typewriter blocks show their colours,
  icons and fonts. Charts, galleries, flash cards, before/after comparisons
  and image maps open right in the app. Half-width sections sit side by side
  on tablets and in landscape. Formulas are typeset, also
  offline; LTI content and drawings on a canvas still open in the browser.
  Test: [AND-006](TESTCASES.md#and-006-en).
- <a id="zu-and-005-1-en"></a>A course's forum opens in the app, from Stud.IP 6.1 on and as far as the
  Stud.IP offers it to the app: search, read and answer discussions, quote
  posts, react with emojis and report posts. People you have hidden stay out
  here as well, and whoever posted anonymously stays anonymous in quotes too.
  Discussions you have read are available offline and are removed when you sign
  out; the data export lists them. Where the Stud.IP does not offer the forum or
  is older, the app leads to it in the browser.
  Test: [AND-005](TESTCASES.md#and-005-en).
- <a id="zu-and-005-2-en"></a>The "Forum" tile above the course list shows the discussions of all current
  courses in one list, newest first. It can be narrowed down to discussions you
  have posted in or subscribed to in Stud.IP.
  Test: [AND-005](TESTCASES.md#and-005-en).
- <a id="zu-and-005-3-en"></a>The forum, its tiles and its widget appear only if the institution has switched the forum on in
  app-connect (`APP_CONNECT_FEATURE_FORUM`, off by default).
  Tests: [AND-005](TESTCASES.md#and-005-en), [AND-023](TESTCASES.md#and-023-en).
- <a id="zu-and-005-4-en"></a>The "New in the forums" widget for the Latest tab shows the three discussions
  with the newest posts and marks unread ones. It leads straight into the
  discussion or to the forums of all courses. Switch it on with "Add widget".
  Test: [AND-005](TESTCASES.md#and-005-en).
- <a id="zu-and-002-1-en"></a>Stud.IP instances below a path, such as `https://example.org/studip/`, can
  be connected: by QR code, by the connect link with the new `path` parameter
  and by typing the address (`example.org/studip`). The app asks for the
  discovery below that base path and accepts only endpoints below it. A site
  is identified by host, port and base path; existing connections to the root
  of a host keep their id
  ([sys-cr/app-connect#6](https://github.com/sys-cr/app-connect/issues/6)).
  Test: [AND-002](TESTCASES.md#and-002-en).
- If your account is blocked for the app, or the institution keeps admin and
  root accounts out, the app says so: after signing you out, and already while
  connecting, by code as well as in the browser. It names Stud.IP in the
  browser as the way that stays open. Until now only a connection error
  appeared (sys-cr/app-connect#61).
- If the institution has set a notice, such as that the app is not an offer of
  the institution, the app shows it once after connecting and asks you to
  confirm it. If you already confirmed it in Stud.IP when creating the QR
  code, the app does not ask again after connecting with that code. It returns
  only when the institution changes the text or you delete all local data
  (sys-cr/app-connect#66).
- <a id="zu-and-020-1-en"></a>When a request finally fails because of an error in Stud.IP or in the app,
  the app shows the HTTP status, the error code and a reference. You can copy
  the details and, if your institution names a support address, prepare an
  e-mail right away. The same error comes up at most every 15 minutes;
  maintenance breaks and errors the app recovers from are left out. So that
  support can place the error, the app sends its version number to your
  institution when connecting, signing in and fetching data, not when loading
  files and pictures, and nothing about you or your device
  (sys-cr/app-connect#65).
  Test: [AND-020](TESTCASES.md#and-020-en).
- The course list and the "Current course" widget on the home screen show the
  picture a course has in Stud.IP. Without one, its initials stand on the
  course colour as before.
- <a id="zu-and-011-1-en"></a>A file first opens a preview with its name and size. From there you open it
  in another app, share it or save it to Downloads. If loading fails, you can
  try again right away.
  Test: [AND-011](TESTCASES.md#and-011-en).
- A whole Blubber chat can be reported from the menu in the chat. Posts show
  the person's profile picture where there is one.
- <a id="zu-and-004-1-en"></a>Adding widgets on the home screen lists every widget with a switch and can
  return to the defaults. To arrange them, drag the widgets into place; with
  TalkBack you move them up or down.
  Test: [AND-004](TESTCASES.md#and-004-en).
- <a id="zu-and-021-1-en"></a>App authenticity check: when a university requires the app check of
  app-connect, the app proves with Key Attestation, when connecting by QR code
  and in the browser, that it is Stud.App from Google Play, and signs every
  renewal of its access with that key. The key lives in the Android Keystore
  and is deleted at sign-out. At the browser sign-in the app names its device
  right at the code exchange. Universities without the check notice nothing.
  When a university refuses the app, the app says whether it needs an update or
  cannot prove itself. Notice "Protection against copied apps" in the guide and
  a paragraph in the privacy policy.
  Test: [AND-021](TESTCASES.md#and-021-en).

#### Changed

- <a id="zu-and-012-1-en"></a>The settings start with the pages for appearance, notifications, privacy and
  language; the quick access follows below. It shows the tiles of your university
  first, such as campus management, library and support, then help, support and
  the new tile for the website of Stud.App.
  Test: [AND-012](TESTCASES.md#and-012-en).
- The announcement sync checks with a single request whether the Stud.IP can
  deliver changes only, instead of one per course. This saves the server many
  refused requests.
- <a id="zu-and-012-2-en"></a>The link to the website under About tells the site that the visit comes from
  the app and, when the app runs in English, the language. The site then shows
  a voluntary donation prompt. The link carries nothing about you or your
  device.
  Test: [AND-012](TESTCASES.md#and-012-en).
- The app has a new design that follows the iOS app in layout, spacing and
  wording: home, signing in, courses and catalogue, files, messages,
  announcements, Blubber, events and timetable, Courseware, and the settings.
  Loading, empty and error states say what is happening and what you can do.
- <a id="zu-and-001-2-en"></a>While connecting, errors appear right above the button instead of in a
  dialog. Once a code has expired, the button leads to signing in with the
  browser. The QR scanner says when there is no camera; if you refused access,
  a button leads to the app's system settings.
  Test: [AND-001](TESTCASES.md#and-001-en).
- Files are grouped by course, the course with the newest file first. The
  search finds files by name as well.
- <a id="zu-and-007-2-en"></a>The message search also finds text inside messages. New messages, replies
  and forwards share one form; sending now needs a subject too.
  Test: [AND-007](TESTCASES.md#and-007-en).
- <a id="zu-and-007-1-en"></a>The course search finds the semester and the lecturers as well as the title
  and the number. The app asks for the lecturers' names only when you search
  and does not store them on the device.
  Test: [AND-007](TESTCASES.md#and-007-en).
- <a id="zu-and-010-1-en"></a>The event list shows all upcoming events, the next one first.
  Test: [AND-010](TESTCASES.md#and-010-en).
- Hidden people have a page of their own in the settings.

#### Removed

- The switch for the entries in the device search. The app no longer puts anything
  there and deletes what earlier versions stored.

#### Fixed

- <a id="zu-and-015-1-en"></a>Settings: when you take the notification permission away in the Android
  settings, the switches in the app read "off" and say why. They kept reading
  "on" although nothing arrived any more. Once you allow notifications again,
  your earlier choice counts.
  Test: [AND-015](TESTCASES.md#and-015-en).
- The canteen card on the home screen follows a change of the app
  language right away.
- <a id="zu-and-019-1-en"></a>When you remove your device in Stud.IP under "Stud.App connection", the app
  notices it the next time it contacts your institution, deletes the
  institution's data on the phone and tells you. Until now the data stayed on
  the device and the notice was missing.
  Test: [AND-019](TESTCASES.md#and-019-en).
- If a Blubber post cannot be queued or an edit cannot be saved, your text
  stays in the input field and the app tells you.
- While connecting, the keyboard no longer covers the address field, and
  nothing behind the browser sign-in can be tapped any more.
- <a id="zu-and-001-1-en"></a>After signing in, the "Recent files" tile on the home screen fills on its
  own, not only after the files section is opened. Until then it says that the
  files are being loaded.
  Test: [AND-001](TESTCASES.md#and-001-en).
- <a id="zu-and-011-2-en"></a>Scanning a document asks for the camera permission instead of crashing the
  app and leads to the settings after a refusal. When a page cannot be read,
  no incomplete PDF is made and the photos are kept.
  Test: [AND-011](TESTCASES.md#and-011-en).
- <a id="zu-and-008-1-en"></a>When only the server’s answer was lost, the app does not send a Blubber
  message a second time. This includes the first message of a new chat, and a
  second try does not create a second chat, not even when you closed the app in
  between: an unfinished chat is back in the form, where you can continue or
  discard it. Its message can only be changed while it certainly has not reached
  the server. When the chat may already exist in Stud.IP, the app tells you
  before discarding that it stays there. Once it is finished, the next one starts with
  an empty form.
  Test: [AND-008](TESTCASES.md#and-008-en).
- An interrupted renewal of the sign-in no longer signs you out.
- When a new attempt to connect fails, the authenticity check of the existing
  connection stays intact, even when two attempts overlap.
- When your device cannot produce the authenticity check right now, you stay
  signed in and the app tries again later.
- <a id="zu-and-003-2-en"></a>A cancelled, refused or replaced sign-in also ends at the server, where the
  Stud.IP offers that, even if you quit the app half-way.
  Tests: [AND-003](TESTCASES.md#and-003-en), [AND-022](TESTCASES.md#and-022-en).
- <a id="zu-and-003-3-en"></a>Signing out also works while the app is renewing its sign-in, and then ends
  the new sign-in at the server as well.
  Test: [AND-003](TESTCASES.md#and-003-en).
- <a id="zu-and-003-1-en"></a>After signing out, late answers such as the menu or the details of your
  institution are no longer stored on the device.
  Test: [AND-003](TESTCASES.md#and-003-en).
- When the stored sign-in is damaged, the app starts signed out and deletes the
  data on the device instead of crashing at every start.
- When the file area of a course is switched off, the files overview no longer
  reports a loading error.
- <a id="zu-and-009-2-en"></a>When a long list breaks off early, the app no longer deletes the missing
  entries from the device.
  Test: [AND-009](TESTCASES.md#and-009-en).
- <a id="zu-and-013-1-en"></a>Drafts of messages and announcements and the place in events and Courseware
  are kept when you rotate the device.
  Test: [AND-013](TESTCASES.md#and-013-en).
- When you rotate the device while a mass mail or announcement is being sent, the
  form closes with a confirmation afterwards. Until now it stayed open and
  invited you to send again.
- <a id="zu-and-009-1-en"></a>When events, messages, files, announcements or chats could not be loaded,
  the app says so and offers another try instead of showing an empty list.
  After a start without a network it loads what is missing.
  Test: [AND-009](TESTCASES.md#and-009-en).
- A message can be forwarded only once its text is loaded.
- A pairing code is sent only to the Stud.IP it was issued for.
- With endings such as `ac.at`, too, external links count as your university’s
  only when they really belong to it.
- Blubber asks for news only while the chat is visible and jumps to the right
  message when it opens.
- <a id="zu-and-004-2-en"></a>Widgets you moved on the home screen keep their place. When resetting
  removes the chat tile, the app asks first, because this deletes the stored
  chats.
  Test: [AND-004](TESTCASES.md#and-004-en).
- The canteen tile opens on your favourite canteen and moves to the new day at
  midnight.
- The widget with the next event takes over new data at once. Android’s file
  picker learns about signing in and out.
- <a id="zu-and-014-1-en"></a>TalkBack can trigger the back button and the colour cards.
  Test: [AND-014](TESTCASES.md#and-014-en).
- If the device’s key store does not answer for the moment, you stay signed in
  and your data stays on the device. Until now the sign-in counted as lost.
- <a id="zu-and-021-2-en"></a>A wrong clock on your device no longer ends your sign-in where the institution
  checks that the app is genuine.
  Test: [AND-021](TESTCASES.md#and-021-en).
- If saving on the device fails after a connection code, the app says so and
  lets you go on instead of crashing.
- The course catalogue offers the current semester also where your Stud.IP has
  more than 30 semesters.
- If the app cannot load the semesters at the start, the course lists of the
  individual semesters stay.
- Your personal files show subfolders only inside their folder, no longer on the
  top level as well.
- <a id="zu-and-008-2-en"></a>While a Blubber message waits for another try, the later ones of the same chat
  wait too. They arrive in the order you wrote them.
  Test: [AND-008](TESTCASES.md#and-008-en).
- A chat you no longer belong to in Stud.IP disappears from the device with its
  messages.
- Blubber recognises you without a network too: your own messages stand on the
  right side, and you can no longer hide yourself. "Leave chat" and inviting
  take effect only once on a double tap.
- <a id="zu-and-008-3-en"></a>Waiting Blubber messages go out even when no chat is open: after the start,
  after returning to the app and while it is open. A message leaves the device
  only under the name of the person who wrote it.
  Test: [AND-008](TESTCASES.md#and-008-en).
- Tapping a picture in a Blubber message opens web addresses only. A message can
  no longer start another app that way.
- The list of hidden people shows the correct date instead of a day in January
  1970.
- <a id="zu-and-006-2-en"></a>Very large or very tall pictures in Courseware no longer crash the app. A
  gallery shown as a grid has at most 60 pictures and leads to the browser for
  the rest.
  Test: [AND-006](TESTCASES.md#and-006-en).
- <a id="zu-and-006-3-en"></a>Courseware shows the current state when opened again and frees the memory of
  its pictures when closed. The list of learning units reloads by pulling down.
  Test: [AND-006](TESTCASES.md#and-006-en).
- Deleting one of your own Blubber messages while it is being edited ends the
  edit too.
- When the system ends the app during a download, its notification says after
  the next start that the file could not be downloaded, instead of loading
  forever. The unfinished file is deleted.
- <a id="zu-and-016-1-en"></a>When Stud.IP does not answer while a message, a mass mail or an announcement
  is being sent, the app says that the text may have arrived all the same. On
  the next try it first looks in your sent messages or in the announcements and
  does not send the text twice when it is there.
  Test: [AND-016](TESTCASES.md#and-016-en).
- When the connection breaks after a file was uploaded, the file still shows up
  in its folder if it arrived.
- While you write a message, a mass mail or an announcement, the tab bar is
  hidden, so a tap on a tab no longer discards the draft. A double tap on "Send"
  sends a mass mail or an announcement only once.
- A sign-in is stored completely or not at all, even when the storage is full or
  the app ends meanwhile. Before, half of one could be left that could not be
  renewed. Signing out removes the key of your calendar from the device at once.
- When something else in the network answers instead of Stud.IP, such as a
  maintenance page, the app no longer deletes stored entries. A single unusual
  value in an answer no longer makes it crash.
- When the institution requires the authenticity check and the sign-in in the
  browser came without it, the app says so instead of suggesting another try.
- A Blubber message you discard while it is being sent does not come back. When
  you leave the chat before the edit or deletion of a message is answered, the
  app shows what the server holds again.
- Removing the chat tile while a new chat is being created no longer offers that
  chat to be continued.
- When a forum reply gets no answer from the server, the app remembers that after
  you leave the thread too: the next time you send, it looks first instead of
  posting twice.
- A message you read stays read, even without a connection at that moment. The
  app tells the server with the next refresh.
- Notifications about news miss nothing any more when the clock of the device is
  wrong.
- The data export now also lists expired announcements, what you have read,
  opened files that are gone, your roles and the arrangement of the course pages.
  What it leaves out is named with the reason.
- When the camera cannot be started, for example because it is blocked, scanning
  the QR code says so instead of crashing the app.
- When you cancel opening a file in the Files app, the download ends as well.
- **Settings → License** now also holds the license texts of the components in
  use, and the list of the components is complete.
- Times follow your device's setting for the 12-hour or 24-hour clock, whatever
  the language.
- <a id="zu-and-014-2-en"></a>TalkBack names search fields and the chat input even when they already hold
  text, says who is chosen when you pick people, and reads out the progress
  while many messages are being marked. A check mark now shows the choice as
  well.
  Test: [AND-014](TESTCASES.md#and-014-en).
- The app follows at once when you turn animations off or high-contrast text on.
  Course initials stay inside their square with large fonts, and long
  announcement titles show in full.
- Buttons keep their colour and show progress while they work, and the search
  key closes the keyboard.
- Course colours stay distinguishable when a university has set black, white or
  grey as its colour. Code samples in Courseware read the same in dark mode as
  in light mode.
- Tapping the star in the cafeteria tile again takes the favourite back.
- “Add widget” offers chats only where your university offers Blubber, and “Help
  & guides” shows only what it has. When it switches the forum off, an open
  forum page closes.
- The app says so when no browser can be opened. A double tap on “Open in
  Stud.IP” opens one tab only.
- Before “Switch university” the app now says that this deletes all local data
  of the current university.
- Files: a search without a match says “No results” instead of “No files yet”.
  “My files” stays within reach when the files of your courses do not load, and
  the app says when a refresh failed.
- <a id="zu-and-011-3-en"></a>Files: when an upload or a preview fails, the app names the possible reasons
  instead of always a network error. The progress bar stays until the last of
  two files is uploaded.
  Test: [AND-011](TESTCASES.md#and-011-en).
- <a id="zu-and-013-2-en"></a>When you turn the device, the file preview, the recognised text of a scan and
  expanded sections in Courseware stay open. Courseware reopens the page you
  were reading if Android ended the app meanwhile.
  Test: [AND-013](TESTCASES.md#and-013-en).
- Copies made for viewing a file or while scanning are deleted at the next start
  once they are a day old.
- The before and after comparison in Courseware can now be moved with TalkBack
  as well.
- <a id="zu-and-018-1-en"></a>Calendar subscription: when no app on the device accepts subscriptions, the
  app says so instead of opening an empty chooser. It asks before resetting the
  key and confirms it afterwards.
  Test: [AND-018](TESTCASES.md#and-018-en).
- <a id="zu-and-010-2-en"></a>The timetable you print or save as a PDF has the course colours from the
  screen and names time and room. TalkBack reads weekday, time and room of each
  block.
  Test: [AND-010](TESTCASES.md#and-010-en).
- With full storage, changing a setting no longer ends the app.
- Writing announcements: the app shows the end date correctly in every time zone
  and names the 30 days that apply without a date for new announcements too.
- The participant list as CSV shows umlauts correctly in spreadsheets and names
  columns and roles in your language. A list shared earlier is no longer
  overwritten.
- Courses and dates say when refreshing failed. “Try again” also helps when the
  app’s storage could not be read for a moment.
- <a id="zu-and-013-3-en"></a>When you turn the device, search texts, expanded lists and open questions
  stay.
  Test: [AND-013](TESTCASES.md#and-013-en).
- When you delete two announcements shortly after each other, the second
  deletion is no longer lost.
- Reports: without a mail app, Stud.App names the address and copies it if you
  like. When a report goes to the Stud.App support, the e-mail names your
  university.
- <a id="zu-and-017-1-en"></a>Chat: a message you started stays when you edit another one in between or
  Android ends the app in the background. People you hid no longer appear in the
  search inside a channel.
  Test: [AND-017](TESTCASES.md#and-017-en).
- Chat: a channel opened from a link shows its name and input the first time
  too. A channel you may read again opens without a restart. When the
  participants cannot be loaded, the app says so.
- Messages: your own messages no longer offer a reply to yourself, and the
  selection names the number of messages picked.
- TalkBack also reads the time of messages, the name when removing a recipient,
  and what a long press in the chat opens. The crosses next to the names are
  easier to hit.
- Settings › Privacy names both uses of the camera, and the help for the course
  page uses the names shown in the menu.

<a id="v1.0.3-en"></a>

### [1.0.3] – 2026-11-08

#### Changed

- Section headings are set as on iOS: bold in the secondary text colour, the
  chevron at the end of the line, with room before the block below. On
  Latest the overview starts with room below its header, and the Blubber
  block has a heading like every other block.
- When the university names no support address, content reports go to
  support@studapp2.de; until now the action was missing then. The prepared
  email holds only the kind and ids of the content and the time, no content
  and no names; you send it yourself. The privacy text says which emails
  reach the publisher: those you send to support@studapp2.de yourself.

#### Fixed

- Profile pictures fill the circle even when the uploaded image is small.
- People hidden on this device no longer show up in previews and counts:
  neither in the Blubber list nor on a course's chat card or the tile on
  Latest. Their unread messages are not counted on Latest or at the Messages
  tab.
- Long courseware texts and announcements with unusual HTML no longer make the
  app stall, and the announcement search responds faster.
- The next-event widget redraws after every refresh, after signing in and
  out and when the shown event ends, instead of leaving a past event in
  place. If reading fails once, the state shown last stays.
- News notifications only report fresh items by other people: after turning
  notifications or background refresh back on there is no backlog, and your
  own activities and those of hidden people are left out.
- Pictures in courseware texts that Stud.IP embeds relative to the
  university's address (as in the courseware tutorial) show again, instead of
  appearing as an external picture with their address as text. When the alt
  text merely repeats the address, the file name stands in for it.
- When a courseware text links to a file of the university, the link starts
  with the file icon of the files area, and the file opens in the app as in a
  download block instead of in the browser.
- When a courseware text places a picture next to its text with a table (as
  in the courseware tutorial), picture and text now stand one below the other
  at full width, the picture in its place instead of at the end of the block.

<a id="v1.0.2-en"></a>

### [1.0.2] – 2026-11-07

#### Added

- When a Stud.IP address has no usable Stud.App connection yet, the app says
  so kindly and offers "Request the connection": a prepared email to Stud.App
  support with the address. Nothing leaves the device until it is sent.

#### Changed

- The tab bar floats above the content as a capsule, as on iOS, and the
  content scrolls on beneath it. The active tab sits on its own capsule in the
  accent colour; with the keyboard open the bar steps aside.
- The top bar is compact as on iOS: the title is centred, and the double gap
  below the status bar is gone.
- *Settings › About* holds the complete legal notices: author and copyright,
  the license with the additional terms, the right to convey and the absence
  of warranty. The additional terms under section 7 only require these
  notices to keep the author attribution and the license notice; wording and
  place are free.

#### Fixed

- Edge-to-edge display works without the window calls that Android 15
  deprecates. The system bar icons follow the light or dark mode chosen in
  the app.

<a id="v1.0.1-en"></a>

### [1.0.1] – 2026-11-05

#### Added

- Colour scheme "Stud.IP" in the classic blue of the Stud.IP web interface.

#### Fixed

- In the upcoming events on Latest and in a course's schedule plan and full
  schedule, the colour bar sits at the same place in every row.

<a id="v1.0.0-en"></a>

### [1.0.0] – 2026-11-02

#### Added

- First release of Stud.App for Android: courses, events, files,
  announcements, messages and Blubber from your university's Stud.IP. Which
  features appear is up to the university and its `app-connect` plugin.
- Connect the app to a Stud.IP instance with the `app-connect` plugin: scan
  the QR code from *Profile › Settings › Stud.App connection* (pairing without
  a second sign-in), open a connect link, or enter the address and sign in in
  the browser. The app checks the instance's discovery and asks to confirm
  name and host first; the device then appears in the instance's device list.
- The sign-in happens in the browser at the university (OAuth 2.0 with PKCE):
  the app never sees the password. Tokens and iCal keys are sealed with
  AES-GCM under a non-exportable Android Keystore key.
- The app says so when the device was removed in Stud.IP, deletes the site's
  data and offers to connect again.
- Five tabs: Latest, Events, Files, Messages and Courses.
- The first tab **Latest**: the profile picture opens the settings, the next
  session that takes place leads with its start and room, pinned courses are
  tiles in their colour, and announcements, messages, files, mensa and the
  chat are tiles of your choosing.
- Courses per semester with course colours, participants and a search; the
  course catalogue searches what the site offers.
- The course page opens with a head in the course colour and the next session,
  followed by the schedule plan and tiles for lecturers, participants (for
  lecturers), files and announcements.
- Enrolling goes through Stud.IP, and the app follows the enrolment: a waiting
  list or a draw can take days; it tells you when the place comes through.
- Read the Courseware of a course: a card on the course page (when the site
  reports `courseware`) opens the learning units, the table of contents and
  the pages with text, pictures, links, documents, audio and video. Locked
  pages stay locked, everything the app does not show opens exactly that page
  in the browser. Nothing is stored beyond the session.
- Lecturers and tutors edit and delete the announcements of their courses:
  "Bearbeiten" opens the composer with title, text and end date, "Löschen"
  asks first. Available in the announcement detail of the course and of the
  announcement feed; Stud.IP decides each request, a refusal is shown.
- "Mark all as read" in Announcements marks the unread announcements the list
  shows, narrowed by the search. In selection mode with nothing selected the
  action does the same.
- Colour schemes under Settings › Appearance: the site's own (from the accent
  colour in its discovery), Aurora and eight more, all derived with the same
  contrast rules. The choice stays on the device after sign-out.
- Course colours follow Stud.IP's colour group; group 0 is a colour of its
  own. A course can take any of the scheme's nine tones on this device, from
  the course page's menu or by a long press in the course list or the
  timetable.
- Course dates as a list and as a semester's weekly plan, with topic and room;
  the menu saves or prints the plan as a PDF.
- Calendar subscription: the app hands your dates to the device's calendar;
  it fetches the personal key from the site where its app-connect offers that.
  The subscription continues after sign-out, and the key can be reset.
- Cancelled sessions carry a "Cancelled" mark in lists and the session detail
  and never count as the next session; the home screen widget skips them.
- Where the site's discovery announces the `eventPlaces` feature, the room of
  the next session on the course page and in the session detail opens the map
  or the site's room finder.
- Reminders before sessions (10 min, 30 min or 1 h), planned on the device for
  the next two weeks; the lock screen names no course. Signing out withdraws
  them.
- The files of your courses as folders, with details and a preview, download,
  sharing and upload; recently opened files appear on Latest.
- A document scanner: photograph, collect further pages, upload as a PDF. The
  text recognition runs on the device.
- Integration with the file manager: the folders of your courses appear there
  as a provider of their own.
- Read the messages of the Stud.IP inbox, filter for unread ones, mark them as
  read, and write and send messages.
- The Blubber chat, shown by choice through the "Blubber chats" tile: the
  stream, direct chats and the chats of your courses, writing, editing your
  own messages, searching and viewing pictures. Only with that tile does the
  app fetch any chat data at all.
- The canteen menu through OpenMensa, with one canteen as a favourite, and the
  university's links, where its app-connect announces them.
- A home screen widget with the next session.
- Background refresh with notifications about what is new: the notification
  names the courses (one course by its name, two or three as a list, more as
  a count). The names come from the course cache on the device, never the items
  themselves; a locked screen shows only the counts.
- The settings are organised into pages (Appearance, Notifications & refresh,
  Privacy, Language) below the profile card and quick access.
- The profile card in the settings shows the profile stored on the device at
  once and then the live one; offline it keeps the stored profile instead of
  an error. It is wiped at sign-out, and the data export falls back to it
  offline.
- Settings › Privacy: a switch for the entries in the device search, and the
  state of the notification and camera permissions.
- The app's language: like the device, German, English or as in your Stud.IP
  profile.
- A data export as JSON and as a PDF with a cover page (creation date,
  university, the number of entries per section and what is not in the export
  and why), then the sections profile, courses, messages, opened files, chats
  and app settings, followed by what only the Android app stores, with page
  numbers "x / y". It shows only what the JSON export holds; long texts stay
  in the JSON. Plus "Delete all local data".
- No purchases, no advertising, no tracking or analytics libraries; the app
  collects no usage data. The Privacy settings page ends with a link to the
  privacy policy (the app's and, where the site names one, the institution's).
- Accessibility to WCAG 2.2 AA: TalkBack, large text, increased contrast,
  reduced motion and an additional low-barrier mode.
- A help overview lists every in-app help topic; Settings › Help & guides also
  explains the course page and the profile and settings.
- Settings › About names the author, links the source repository and opens the
  bundled license texts (GPL-3.0, the additional terms under section 7 in
  `SUPPLEMENTAL-TERMS.txt`, the app-store permission).
- License: GPL-3.0-or-later with additional terms under section 7
  (`SUPPLEMENTAL-TERMS.txt`): the legal notices keep "Stud.App by Bodo Steffen"
  and the license notice; place and design are free, modified versions are
  marked. Settings › About states the copyright, the right to redistribute and
  the disclaimer of warranty.
