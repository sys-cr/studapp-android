# Anwender-Handbuch: Stud.App für Android

**Deutsch** · [English](#english)

Stud.App ist dein Campus in der Tasche: eine kostenlose, quelloffene
Android-App für die Lernplattform [Stud.IP](https://www.studip.de). Die App
verbindet sich mit dem Stud.IP deiner Hochschule und, wenn sie den Speiseplan
anbietet, dafür mit OpenMensa. Dieses Handbuch führt durch die wichtigsten Funktionen.

Welche Funktionen du siehst, legt deine Hochschule fest. Sie bindet die App über
das Stud.IP-Plugin `app-connect` an und entscheidet dort, welche Bereiche
angeboten werden. Fehlt eine hier beschriebene Funktion, bietet deine Hochschule
sie nicht an.

---

## Anmelden

**Mit dem QR-Code (ohne zweite Anmeldung):**

1. Melde dich am Rechner in Stud.IP an und öffne **Profil › Einstellungen ›
   Stud.App Verbindung**. Erzeuge dort einen QR-Code; er ist 5 Minuten gültig.
2. Öffne Stud.App und tippe auf **QR-Code scannen**. Die App fragt erst jetzt nach
   der Kamera und nutzt sie hier nur, um den Code zu lesen; später braucht sie nur
   **Dokument scannen**.
3. Prüfe Name und Adresse der Hochschule und tippe auf **Verbinden**. Die App
   zeigt, mit wessen Konto sie verbunden ist.

Ist der Code abgelaufen oder schon verwendet, erzeuge einen neuen oder melde dich
im Browser an. Ist Stud.App noch nicht installiert, öffnet der Scan mit der
Kamera des Telefons eine Seite mit Store-Links; nach der Installation scanne den
Code erneut in der App.

**Mit der Adresse:**

1. Öffne Stud.App und gib die Adresse deines Stud.IP ein (zum Beispiel
   `studip.example.org`). Liegt dein Stud.IP unter einem Pfad, gib ihn mit
   ein, zum Beispiel `example.org/studip`.
2. Prüfe Name und Adresse der Hochschule und tippe auf **Im Browser anmelden**.
   Es öffnet sich ein Browser-Tab mit **dem Stud.IP-Login deiner Hochschule**.
3. Melde dich mit deinem gewohnten Stud.IP-Account an. Der Browser kehrt zur App
   zurück.

In beiden Fällen erscheint das Gerät in Stud.IP auf der Seite **Stud.App
Verbindung**, wo du es jederzeit entfernen kannst. Danach meldet die App, dass
das Gerät entfernt wurde, löscht die Daten der Hochschule auf dem Telefon und
bietet an, sich erneut zu verbinden.

**Hinweis deiner Hochschule.** Hat deine Hochschule einen Hinweis hinterlegt, etwa
dass die App kein Angebot der Hochschule ist, zeigt ihn die App nach dem Verbinden
und lässt ihn dich mit **Verstanden** bestätigen. Hast du ihn schon in Stud.IP beim
Erzeugen des QR-Codes bestätigt, fragt die App nicht noch einmal. Er kommt erst wieder, wenn die
Hochschule den Text ändert oder du alle lokalen Daten löschst.

**Zugang gesperrt oder App für dieses Konto nicht verfügbar.** Deine Hochschule
kann einzelne Konten für die App sperren und Konten mit Admin- oder Root-Rolle
ausschließen. Die App sagt dir das beim Verbinden. Bist du schon verbunden, meldet
sie dich ab, löscht die Daten der Hochschule auf dem Telefon und nennt den Grund.
Ein neuer Versuch hilft dann nicht; Stud.IP im Browser kannst du weiter nutzen.
Fragen dazu beantwortet der Support deiner Hochschule.

Stud.App sieht dein Passwort nie: Du meldest dich direkt bei deiner Hochschule an.
Deine Sitzung wird sicher auf dem Gerät gespeichert, und deine Daten bleiben auf
dem Gerät.

Zum Abmelden öffne die **Einstellungen** und wähle **Abmelden**. Das löscht deine
Anmelde-Tokens und die in der App gespeicherten Daten der Hochschule. Dateien, die du in
„Downloads“ gespeichert hast, die Anmeldung im Browser, ein Kalender-Abo und deine
Einstellungen zum Erscheinungsbild bleiben.

**Hochschule wechseln** in den Einstellungen meldet dich ebenfalls ab, löscht dieselben Daten
und führt zurück zum Verbinden.

---

## Die Haupt-Tabs

Nach der Anmeldung hat die App fünf Tabs am unteren Rand:

- **Aktuelles**: die nächsten Termine (die nächste stattfindende Sitzung vorn, mit
  Beginn und Raum), neue Ankündigungen, Dateien und Nachrichten und deine
  angepinnten Veranstaltungen als Kacheln in ihrer Farbe.
- **Termine**: deine Termine und dein Stundenplan.
- **Dateien**: deine Veranstaltungs-Dateien.
- **Nachrichten**: dein Stud.IP-Postfach.
- **Veranstaltungen**: deine belegten Veranstaltungen und das Vorlesungsverzeichnis.

Dein Profilbild oben links in **Aktuelles** öffnet die Einstellungen. Ankündigungen
erreichst du über ihren Block in Aktuelles.

---

## Veranstaltungen

Der **Veranstaltungen-Tab** zeigt die Veranstaltungen, die du belegt hast,
gefiltert nach Semester. Über die Semester-Auswahl oben wechselst du das Semester.

Tippe auf eine Veranstaltung, um ihre **Detailseite** zu öffnen. Oben steht der Kopf
in der Farbe der Veranstaltung mit Art, Titel, Lehrenden, Semester und Ort (ein Tippen
zeigt die Beschreibung) und darunter die nächste Sitzung. Es folgen der
**Ablaufplan** ab der Sitzung danach und Kacheln für **Lehrende**, **Teilnehmende**
(nur für Lehrende), **Dateien** und **Ankündigungen**, dann der Chat der
Veranstaltung. Im Menü oben rechts kannst du die Veranstaltung **in Aktuelles
anpinnen** und ihre **Farbe ändern**.

**Karten verwalten:** Welche Karten die Detailseite zeigt und in welcher Reihenfolge,
legst du selbst fest, im Menü oben rechts unter **Karten verwalten …**. Dort
verschiebst du sie und blendest aus, was du nicht brauchst, entweder nur für diese
Veranstaltung oder für alle.

**Farbe einer Veranstaltung:** Jede Veranstaltung trägt die Farbe, die du ihr in
Stud.IP gegeben hast. Über **Farbe ändern** im Menü der Detailseite oder durch
**langes Tippen** in der Liste oder auf einen Block im Stundenplan wählst du eine
andere. Diese Wahl gilt nur in der App auf diesem Gerät und geht beim Abmelden
verloren; die Farbtöne folgen deinem Farbschema.

**Ort einer Sitzung:** Liefert deine Hochschule über das `app-connect`-Plugin die
Räume ihrer Termine, wird der Raum der nächsten Sitzung (auf der Detailseite) und in
der Termin-Ansicht zu einem Menü: **In Karten öffnen** zeigt den Raum in einer
Karten-App deiner Wahl, **Im Raumfinder öffnen** die Raumsuche deiner Hochschule.
Erst dein Tippen gibt Koordinaten und Raumname an die Karten-App weiter. Ohne diese
Angaben bleibt der Raum einfacher Text.

Das **Verzeichnis** (über den Veranstaltungen-Tab erreichbar) lässt dich das
vollständige Vorlesungsverzeichnis deiner Hochschule per Volltext durchsuchen oder
im Studienbereichs-Baum stöbern. Tippe auf eine Veranstaltung, um sie anzusehen;
**In Stud.IP beitreten** bringt dich zum Anmeldeformular im Browser.

**Anmelden und warten:** Nach dem Absprung behält die App die Veranstaltung im
Blick: Einmal am Tag sieht sie nach, ob du inzwischen teilnimmst, und meldet sich,
sobald der Platz da ist. Auf der Katalogseite steht dann **Du nimmst teil** statt
des Knopfes. Beobachtet werden höchstens zehn Veranstaltungen (die älteste fällt
heraus), und das Abmelden beendet die Beobachtung.

## Dateien

Der **Dateien-Tab** listet deine Veranstaltungs-Dateien. Öffne einen Ordner, um
seinen Inhalt zu sehen, und tippe auf eine Datei für eine Vorschau. Du kannst
Dateien auch auf dein Gerät **herunterladen**.

**Hochladen:** In einem Ordner, in den deine Hochschule dich schreiben lässt, bietet
das Menü **Datei hochladen** an; du wählst sie aus der Dateiverwaltung des Geräts.

**Dokument scannen:** Im selben Menü fotografierst du ein Dokument Seite für Seite
mit der Kamera-App deines Geräts. Nach jeder Seite fragt die App, wie es weitergeht:
eine weitere Seite, als PDF hochladen, den Text erkennen oder verwerfen.

**Text erkennen** liest die fotografierten Seiten auf dem Gerät, ohne Netz, und
nichts davon geht an Dritte. Der erkannte Text erscheint zum Lesen; du kannst
einzelne Stellen herauskopieren oder ihn als Textdatei in den Ordner hochladen. Wie
gut er wird, entscheidet das Foto, denn nichts beschneidet oder entzerrt die Seiten:
fotografiere nah, gerade von oben und gleichmäßig beleuchtet. Taugt der Text nicht,
gehst du zurück und lädst das PDF hoch.

## Nachrichten

Der **Nachrichten-Tab** ist dein Stud.IP-Postfach. Tippe auf eine Nachricht, um
sie zu lesen. Du kannst nach ungelesenen Nachrichten filtern und Nachrichten
**senden**. Aus der Lehrenden-Liste einer Veranstaltung
kannst du eine vorbefüllte Nachricht an eine:n Lehrende:n beginnen.

## Courseware

Bietet eine Veranstaltung Courseware an und hat deine Hochschule sie für die App eingeschaltet,
zeigt die Detailseite die Karte **Courseware**. Sie öffnet die Lerneinheiten, das
Inhaltsverzeichnis und die Seiten. Die App zeigt Courseware nur an; bearbeiten und Aufgaben
abgeben geht in Stud.IP. Was sie nicht darstellen kann, öffnet sie im Browser.

## Mensa

Hat deine Hochschule eine Mensa hinterlegt, bietet **Aktuelles** über „Widget hinzufügen“ das
Widget **Mensa** mit den Gerichten des Tages an. Von dort öffnest du den Speiseplan der Woche;
der Stern merkt sich deine bevorzugte Mensa. Der Plan kommt von OpenMensa, siehe
[Datenschutz](#datenschutz).

## Außerhalb der App

**Widget für den Startbildschirm:** Android bietet unter den Widgets eines von Stud.App an. Es
zeigt deinen nächsten Termin.

**Dateiverwaltung:** Die Ordner deiner Veranstaltungen erscheinen in der Dateiverwaltung des
Geräts als eigener Anbieter, sodass andere Apps Dateien daraus öffnen können.

## Forum

Jede Veranstaltung hat unter **Weitere Werkzeuge** die Kachel **„Forum“**. Sie öffnet die Liste der
Diskussionen: angeheftete zuerst, dann nach letzter Aktivität oder, über das Menü darüber,
die neuesten zuerst. Du kannst nach Titel oder Person suchen, **„Nur ungelesene“** blendet
Gelesenes aus. Wer eine Diskussion begonnen hat, zeigt die Liste, sobald du sie einmal geöffnet
hast; bei anonymen Beiträgen nennt sie niemanden. Die Zahl neben dem Punkt sagt, wie viele Beiträge du noch nicht gelesen hast.

Tippe auf eine Diskussion, um sie zu lesen; Stud.IP merkt sich, dass du sie gelesen hast.
Unten schreibst du eine **Antwort**. **„Zitieren“** an einem Beitrag stellt ihn deiner Antwort
voran, ohne die Zitate darin; anonyme Beiträge zitiert die App immer als „Anonym“. Mit dem Smiley reagierst du mit
einem Emoji, ein Tipp auf deine eigene Reaktion nimmt sie zurück. Drückst du lange auf einen
Beitrag, kannst du ihn **melden** oder die **Person ausblenden**, wie im Chat. Ihre Beiträge und
Reaktionen verschwinden dann, ebenso die Diskussionen, von denen die App weiß, dass die Person sie
begonnen hat. Anonyme Beiträge und Zitate bei anderen bleiben sichtbar. Geschlossene Diskussionen
sind gekennzeichnet und nur lesbar.

Klappt das Absenden nicht, bleibt dein Text stehen. Ist unklar, ob er angekommen ist, sagt
die App das und prüft beim erneuten Senden zuerst nach, damit nichts doppelt erscheint.

Die Kachel **„Forum“** über deiner Veranstaltungsliste sammelt die Diskussionen des laufenden Semesters
und deiner Studiengruppen, die mit der letzten Aktivität zuerst. **„Meine“** zeigt nur Diskussionen, in denen du
geschrieben hast, auch anonym; **„Abonniert“** die, die du in Stud.IP selbst oder über ihr Thema abonniert hast.
Bietet eine Veranstaltung ihr Forum nur im Web an, sagt die App das unter der Liste.

In **Aktuelles** kannst du über „Widget hinzufügen“ **„Neues im Forum“** einschalten. Es zeigt die drei
Diskussionen mit den neuesten Beiträgen; ungelesene tragen einen Punkt, einen fetten Titel und die Zahl der
ungelesenen Beiträge. Ein Tipp auf eine Diskussion öffnet sie, ein Tipp auf den Rest des Widgets die
Diskussionen aller Veranstaltungen.

Das Forum erscheint in der App nur, wenn deine Hochschule es dafür eingeschaltet hat. Lesen kannst du es
dort ab Stud.IP 6.1, soweit dein Stud.IP es freigibt. Sonst führt die App zum Forum im Browser. Neue Diskussionen, Bilder und Anhänge findest du ebenfalls dort.

## Chat (Blubber)

Der Chat ist **freiwillig** und zunächst nicht sichtbar. Du schaltest ihn ein, indem du in
**Aktuelles** über „Widget hinzufügen“ das Widget **„Blubber-Chats“** einblendest.
Erst danach ruft die App Chat-Daten ab. Bietet deine Hochschule Blubber nicht an, erscheint
das Widget gar nicht.

### Die Übersicht der Unterhaltungen

Die Liste ist in derselben Reihenfolge aufgebaut, in der du normalerweise suchst:

1. **Öffentliche Kanäle**: für alle an deiner Hochschule sichtbar. Ganz oben steht der
   Stud.IP-weite Stream. Darunter stehen einzelne öffentliche Kanäle, die jemand im Stream
   aufgemacht hat; hat der Kanal keinen eigenen Namen, nennt Stud.IP ihn „Blubber von …“
   plus dem Namen der Person, die ihn angelegt hat. Das ist **kein** Chat mit dieser Person:
   Jede und jeder an deiner Hochschule kann mitlesen und antworten.
2. **Direktchats**: private Unterhaltungen mit einzelnen Personen oder kleinen Gruppen.
3. **Veranstaltungen**: Kanäle deiner eigenen Veranstaltungen, in der Farbe, die du der
   Veranstaltung gegeben hast.
4. **Einrichtungen**: Kanäle von Einrichtungen, meist nur lesbar.

Ungelesene Nachrichten erkennst du an der Zahl rechts in der Zeile. Das Widget in
**Aktuelles** zeigt lediglich, **dass** es Neues gibt, ohne Gesamtzahl, denn dafür müsste die
App im Hintergrund nachfragen.

Jede Zeile trägt ihre Art als Wort mit Symbol („Öffentlich“, „Direktchat“, „Veranstaltung“,
„Einrichtung“), damit die Sichtbarkeit nicht nur an der Farbe hängt. Schreibst du in einem
öffentlichen Kanal, steht über dem Eingabefeld der Hinweis, dass alle mitlesen können.

### Eine Unterhaltung lesen

Tippe eine Zeile an, um den Kanal zu öffnen. Die App zeigt zuerst die jüngsten Nachrichten;
mit **„Ältere Nachrichten laden“** am oberen Rand holst du die Vorgeschichte nach. Ein
Trenner markiert, wo du beim letzten Mal aufgehört hast. Warst du lange weg, kann zwischen
zwei Nachrichten eine **Lücke** stehen; ein Tipp darauf lädt den fehlenden Abschnitt nach.

Während der Kanal offen ist, fragt die App regelmäßig nach neuen Nachrichten. **Es gibt
keine Push-Mitteilungen**: Der Chat meldet sich nicht, während die App geschlossen ist.

### Schreiben

Schreibe deine Nachricht unten in das Eingabefeld und tippe auf Senden. Hat es nicht
geklappt, bleibt sie mit einem Warnhinweis stehen und du kannst sie **erneut senden** oder
**verwerfen**. Nichts geht still verloren, und nach einem Fehler verschickt die App nichts
doppelt. Eigene Nachrichten lassen sich über langes Tippen **bearbeiten** oder **löschen**;
ob das erlaubt ist, entscheidet dein Stud.IP-Server.

### Neuen Direktchat beginnen

Über den Schreibknopf unten rechts suchst du Personen und sammelst sie ein. Der Chat entsteht
**erst mit deiner ersten Nachricht**. Brichst du vorher ab, bleibt kein leerer Chat zurück.
Schlägt ein Schritt fehl, setzt der nächste Versuch dort an, wo es hakte. Im geöffneten Chat
kannst du über das Menü oben rechts unter **Teilnehmende** weitere Personen einladen, Benachrichtigungen ein- und
ausschalten oder den **Chat verlassen**. Andere Personen zu entfernen, erlaubt Stud.IP nicht.

### Suchen

In der Übersicht durchsucht das Suchfeld Kanalnamen und Nachrichten. Innerhalb eines Kanals
findest du über das Menü „Im Kanal suchen“; ein Treffer springt an die passende Stelle und
lädt den fehlenden Abschnitt nach. Die Suche läuft auf dem Server deiner Hochschule.

### Bilder

Profilbilder und Bilder in Nachrichten lädt die App **nur vom Server deiner eigenen
Hochschule**. Liegt ein Bild woanders, siehst du statt des Bildes einen Hinweis und
entscheidest selbst, ob du ihn im Browser öffnest.

### Deine Daten

- Nachrichten laufen ausschließlich zwischen deinem Gerät und dem Stud.IP-Server deiner
  Hochschule.
- Geschlossene Kanäle behalten die jüngsten 50 Nachrichten plus alles, was du noch nicht
  gelesen hast; Älteres wird lokal verworfen und bei Bedarf neu geladen.
- Dein Lesestand bleibt auf dem Gerät.
- Chat-Nachrichten sind Teil des Datenexports und verschwinden beim Abmelden und beim
  Löschen aller lokalen Daten.

## Termine & Stundenplan

Der **Termine-Tab** hat zwei Ansichten:

- **Liste**: anstehende Termine deiner Veranstaltungen mit Uhrzeit, Thema, Ort und
  Art, der nächste oben, **Heute** hervorgehoben. Die Termine der letzten 30 Tage
  blendest du mit der Zeile am Ende der Liste oder über das Menü ein; **Heute
  anspringen** im Menü springt zum heutigen Tag.
- **Stundenplan**: der Wochenplan eines Semesters (Montag bis Freitag) mit den
  regelmäßigen Terminen deiner Veranstaltungen und deinen eigenen, in Stud.IP
  angelegten Einträgen. Er zeigt keine Daten, sondern gilt für jede Woche des
  Semesters. Über die Semester-Auswahl oben wechselst du das Semester; voreingestellt
  ist das aktuelle. Über das Menü sicherst oder druckst du den Plan als PDF.

**Kalender-Abo:** Über das Menü abonnierst du deine Termine im Kalender deines
Geräts. Bietet deine Hochschule das über `app-connect` an, genügt eine Aktion: Die
App holt deinen persönlichen Schlüssel und übergibt den Kalender an das System.
Sonst führt der Weg über die Veröffentlichungsseite in Stud.IP, deren Adresse du in
die App einträgst.

Der Schlüssel ist der ganze Zugang: Wer ihn hat, liest deine Termine mit. Gib den
Feed nicht weiter. Das Abo läuft auch dann weiter, wenn du dich in der App
abmeldest; das Abmelden löscht nur den Schlüssel in der App. Beenden kannst du es in
deinem Kalender. Damit der alte Schlüssel nicht weitergilt, setzt du ihn in der App
zurück (**Schlüssel zurücksetzen** im selben Blatt).

**Ausfälle:** Termine, die in Stud.IP als ausgefallen eingetragen sind, bleiben in den
Listen, tragen aber **Fällt aus** (Symbol und Wort). Sie zählen nie als nächste
Sitzung und erscheinen nicht im Widget.

**Erinnerungen:** Unter **Einstellungen → Mitteilungen & Aktualisierung → Termine**
erinnert Stud.App dich vor jedem Termin deiner Veranstaltungen, 10 Minuten,
30 Minuten oder 1 Stunde vorher. Die Mitteilung nennt Veranstaltung, Beginn und Raum;
auf dem gesperrten Bildschirm steht nur, dass ein Termin bald beginnt. Die
Erinnerungen entstehen auf dem Gerät, ohne Server dazwischen. Geplant wird für die
nächsten zwei Wochen und immer neu, wenn sich deine Termine ändern; ausgefallene
Termine bekommen keine Erinnerung. Ohne Erlaubnis für Mitteilungen bleibt der
Schalter aus. Beim Abmelden werden alle geplanten Erinnerungen gelöscht.
Liegt das Gerät länger unbenutzt da, kann Android eine Mitteilung verzögern. Hat
der Termin dann schon begonnen, entfällt sie.

## Ankündigungen

Ankündigungen sind die News deiner Hochschule und deiner Veranstaltungen. Öffne sie
über ihren Block in Aktuelles; du kannst mehrere auf einmal als gelesen markieren.

---

## Einstellungen

Oben steht dein Profil. Darunter öffnen sich vier Seiten:

- **Erscheinungsbild**: Hell, Dunkel oder wie das Gerät; das **Farbschema**
  (Standard ist das deiner Hochschule, wenn sie eine Farbe angibt, sonst Aurora);
  der **Barrierearm-Modus** mit kräftigeren Kontrasten. Das gewählte Schema bleibt
  auch nach dem Abmelden.
- **Mitteilungen & Aktualisierung**: Aktualisierung im Hintergrund, Mitteilungen
  über Neues in deinen Veranstaltungen und Erinnerungen vor Terminen.
- **Privatsphäre**: der Stand der Berechtigungen für Mitteilungen und Kamera
  und die Datenschutzerklärung.
- **App-Sprache**: wie das Gerät, Deutsch, Englisch oder wie in deinem
  Stud.IP-Profil.

Es folgt der **Schnellzugriff**: zuerst die Kacheln deiner Hochschule
(Campus-Management, Bibliothek, Mensa, Support, IT-Hilfe und Webseite, soweit
hinterlegt), dann Hilfe & Anleitungen, der Stud.App-Support und die
Stud.App-Website.

Danach folgen Rechtliches & Daten (Datenschutz, Impressum, Barrierefreiheit,
Datenexport, alle lokalen Daten löschen), die ausgeblendeten Personen, das Konto und
**Über** mit Version, Autor, Quellcode und Lizenz.

**Datenexport:** Die App stellt aus den Daten, die sie auf dem Gerät gespeichert hat, ein PDF zum
Lesen oder eine JSON-Datei zusammen, die du selbst speicherst oder weitergibst.

---

## Benachrichtigungen und Hintergrund-Aktualisierung

In den **Einstellungen** schaltest du die **Hintergrund-Aktualisierung** ein. Die
App fragt dann in Abständen beim Stud.IP deiner Hochschule nach neuen Inhalten.
Mit eingeschalteten **Benachrichtigungen** meldet sie, wie viel Neues es in deinen
Veranstaltungen gibt und in welchen; Inhalte nennt sie nicht. Eine eigene Mitteilung kommt,
wenn du einen Platz in einer beobachteten Veranstaltung bekommen hast. Die Abfrage läuft direkt zwischen
deinem Gerät und deiner Hochschule; Android bestimmt, wann genau sie stattfindet.

---

## Wenn etwas schiefläuft

Scheitert eine Anfrage an einem Fehler im Stud.IP oder in der App, erscheint
**Etwas ist schiefgelaufen** mit HTTP-Status, Fehlercode und Referenz. Mit der
Referenz findet deine Hochschule den Fehler in ihrem Protokoll. Tippe auf **Angaben
kopieren**, um sie weiterzugeben, oder auf **E-Mail an den Support**, wenn deine
Hochschule eine Adresse nennt; die E-Mail schickst du selbst ab.

Derselbe Fehler meldet sich höchstens alle 15 Minuten. Ist Stud.IP gerade nicht
erreichbar, etwa wegen einer Wartung, kommt kein Hinweis; die gespeicherten Inhalte
bleiben lesbar.

---

## Kosten

Stud.App ist kostenlos. Es gibt keine Käufe, kein Abo, keine Werbung und kein
zusätzliches Konto: Du meldest dich nur mit deinem Stud.IP-Zugang an.

---

## Barrierefreiheit

Stud.App zielt auf WCAG 2.2 Level AA. Die App unterstützt TalkBack, große
Schriftgrößen, hohen Kontrast und reduzierte Bewegung. Die **Einstellungen** haben
zudem einen eigenen Barrierearm-Schalter für einen besonders klaren Modus mit
reduzierten Effekten.

---

## Schutz vor nachgebauten Apps

Die Stud.App ist freie Software: Jede Person darf sie verändern und weitergeben. Damit sich
eine veränderte oder nachgebaute App nicht als Stud.App ausgeben kann, kann deine Hochschule
verlangen, dass die App ihre Echtheit nachweist. Die App erzeugt dann beim Verbinden einen
Schlüssel in der Sicherheits-Hardware deines Geräts, den das Gerät selbst bestätigt (Key
Attestation, ohne Verbindung zu Google), und unterschreibt damit jede Erneuerung ihres
Zugangs. Dieser Schutz setzt die App von Google Play und ein unverändertes Betriebssystem
voraus. Für Apps aus anderen Quellen, etwa F-Droid oder selbst gebaut, und auf Geräten mit
verändertem Betriebssystem, etwa mit Custom-ROM, entsperrtem Bootloader oder Root-Zugriff,
kann er nicht gewährleistet werden. Je nach Einstellung deiner Hochschule kann sich eine
solche App nicht verbinden. Installiere die Stud.App nur von Google Play, und gib deine
Zugangsdaten nur auf der Anmeldeseite deiner Hochschule ein.

Meldet die App, dass deine Hochschule eine aktuelle Stud.App verlangt, aktualisiere sie über
Google Play und verbinde sie neu.

## Datenschutz

- Du meldest dich direkt bei deiner Hochschule an: Stud.App sieht dein Passwort
  nie.
- Deine Daten werden **nur auf deinem Gerät** zwischengespeichert.
- **Keine externen Tracker oder Ad-SDKs.**
- Die App spricht mit dem Stud.IP deiner Hochschule. Bietet sie den Speiseplan an, lädt die App
  ihn von OpenMensa (openmensa.org); dabei werden deine IP-Adresse und die Kennung der Mensa
  übertragen. Webseiten, Karten und E-Mails öffnen sich erst, wenn du sie antippst.
- Beim Verbinden, beim Anmelden und beim Abruf von Daten nennt die App deiner
  Hochschule ihre Versionsnummer, keine Angaben zu dir oder deinem Gerät.
- Die **Einstellungen** lassen dich jederzeit alle lokalen Daten löschen und dich
  abmelden.

## English

Stud.App is your campus in your pocket: a free, open-source Android app for
the [Stud.IP](https://www.studip.de) learning platform. The app connects to
your university's Stud.IP and, if your university offers the canteen menu, to OpenMensa for it.
This guide walks through the main features.

Your university decides which features you see. It connects the app through the
Stud.IP plugin `app-connect` and chooses there which areas are offered. If a
feature described here is missing, your university does not offer it.

---

### Signing in

**With the QR code (no second sign-in):**

1. On your computer, sign in to Stud.IP and open **Profile › Settings ›
   Stud.App connection**. Create a QR code there; it is valid for 5 minutes.
2. Open Stud.App and tap **Scan QR code**. The app asks for the camera only now
   and uses it here only to read the code; later only **Scan document**
   needs it.
3. Check the university's name and address, then tap **Connect**. The app shows
   whose account it is connected to.

If the code has expired or was used already, create a new one or sign in in the
browser. If Stud.App is not installed yet, scanning the code with the phone's
camera opens a page with store links; after installing, scan the code again in
the app.

**With the address:**

1. Open Stud.App and enter the address of your Stud.IP (for example
   `studip.example.org`). If your Stud.IP sits below a path, include it, for
   example `example.org/studip`.
2. Check the university's name and address and tap **Sign in with browser**. A
   browser tab opens with **your university's own Stud.IP login**.
3. Sign in with your usual Stud.IP account. The browser returns you to the app.

Either way the device appears on the **Stud.App connection** page in Stud.IP,
where you can remove it at any time. After a removal the app tells you that the
device was removed, deletes the university's data on the phone and offers to
connect again.

**Notice from your university.** If your university has set a notice, such as that
the app is not an offer of the university, the app shows it after connecting and
asks you to confirm it with **Got it**. If you already confirmed it in Stud.IP when
creating the QR code, the app does not ask again. It returns only when the university changes
the text or you delete all local data.

**Access blocked, or app not available for this account.** Your university can block
single accounts for the app and keep admin and root accounts out. The app tells you
while connecting. If you are connected already, it signs you out, deletes the
university's data on the phone and names the reason. Trying again does not help
then; you can still use Stud.IP in the browser. Your university's support can answer
questions about it.

Stud.App never sees your password: you log in directly with your university. Your
session is stored securely on the device, and your data stays on the device.

To sign out, open **Settings** and choose **Sign out**. This deletes your sign-in
tokens and the university's data stored in the app. Files you saved to "Downloads", the sign-in
in the browser, a calendar subscription and your appearance settings stay.

**Switch university** in the settings signs you out as well, deletes the same data and leads back
to connecting.

---

### The main tabs

Once you're signed in, the app has five tabs along the bottom:

- **Latest**: your upcoming sessions (the next one that takes place first, with
  its start and room), new announcements, files and messages, and your pinned
  courses as tiles in their colour.
- **Schedule**: your events and your timetable.
- **Files**: your course files.
- **Messages**: your Stud.IP inbox.
- **Courses**: your enrolled courses and the course catalogue.

Your profile picture at the top left of **Latest** opens the settings.
Announcements open from their block in Latest.

---

### Courses

The **Courses tab** shows the courses you're enrolled in, filtered by semester.
Use the semester picker at the top to switch semesters.

Tap a course to open its **detail page**. At the top is the head in the course's
colour with kind, title, lecturers, semester and place (a tap shows the description),
with the next session below it. Then come the **schedule plan** from the session
after that and tiles for **lecturers**, **participants** (lecturers only), **files**
and **announcements**, followed by the course chat. The menu at the top right lets
you **pin the course to Latest** and **change its colour**.

**Managing the cards:** which cards the detail page shows, and in which order, is
up to you, in the menu at the top right under **Arrange cards …**. You move them
there and hide what you do not need, either for this course alone or for all of
them.

**Course colour:** every course carries the colour you gave it in Stud.IP. Use
**Change colour** in the detail page's menu or **long-press** it in the list or its
block in the timetable to pick another. The choice applies in the app on this device
only and is dropped when you sign out; the shades follow your colour scheme.

**Place of a session:** if your university delivers the rooms of its sessions through
the `app-connect` plugin, the room of the next session (on the detail page) and in
the session view becomes a menu: **Open in maps** shows the room in a map app of your
choice, **Open in the room finder** your university's room search. Coordinates and
room name only go to the map app when you tap. Without that data the room stays plain
text.

The **directory** (reachable from the Courses tab) lets you search the full course
catalogue of your university by full text or browse the study-area tree. Tap a
course to view it; **Join in Stud.IP** takes you to the join form in the browser.

**Signing up and waiting:** after that jump the app keeps an eye on the course: once
a day it looks whether you are taking part by now, and tells you as soon as the place
has arrived. The catalogue page then reads **You take part** instead of showing the
button. At most ten courses are watched (the oldest drops out), and signing out
ends the watching.

### Files

The **Files tab** lists your course files. Open a folder to see its contents and
tap a file to preview it. You can also **download** files to your device.

**Uploading:** in a folder your university lets you write to, the menu offers
**Upload file**; you pick it from the device's file manager.

**Scanning a document:** the same menu photographs a document page by page with your
device's camera app. After each page the app asks how to go on: another page, upload
as a PDF, recognise the text, or discard.

**Recognise text** reads the photographed pages on the device, without a network,
and none of it goes to anyone else. The recognised text appears for you to read; you
can copy single passages out of it or upload it to the folder as a text file. How
good it gets is decided by the photo, because nothing crops or straightens the
pages: photograph close, straight from above and evenly lit. If the text is no good,
go back and upload the PDF.

### Messages

The **Messages tab** is your Stud.IP inbox. Tap a message to read it. You can
filter to unread messages and **send** messages. From a course's
lecturer list you can start a pre-filled message to a lecturer.

### Courseware

If a course offers Courseware and your university has switched it on for the app, the detail page
shows the **Courseware** card. It opens the learning units, the table of contents and the pages.
The app only shows Courseware; editing it and handing in tasks happens in Stud.IP. What the app
cannot show, it opens in the browser.

### Canteen

If your university has set up a canteen, the **Latest** tab offers the **Cafeteria** widget with
the dishes of the day under "Add widget". From there you open the menu of the week; the star
remembers your favourite canteen. The menu comes from OpenMensa, see [Privacy](#privacy).

### Outside the app

**Home-screen widget:** among its widgets Android offers one from Stud.App. It shows your next
event.

**File manager:** the folders of your courses appear in the device's file manager as a provider of
their own, so other apps can open files from there.

### Forum

Every course has a **"Forum"** tile under **More tools**. It opens the list of discussions: pinned
ones first, then by latest activity or, using the menu above the list, newest first. You can
search by title or person, and **"Unread only"** leaves out what you have read. Who started a
discussion appears once you have opened it; for anonymous posts the list names nobody. The number next
to the dot tells you how many posts you have not read yet.

Tap a discussion to read it; Stud.IP remembers that you did. Write a **reply** at the bottom.
**"Quote"** on a post puts it in front of your reply, without the quotes inside it; the app always quotes anonymous posts as
"Anonymous". The smiley adds an emoji reaction, and tapping your own reaction takes it back.
Press and hold a post to **report** it or to **hide the person**, as in the chat. Their posts and
reactions disappear then, and so do the discussions the app knows that person started. Anonymous
posts and quotes by others stay visible. Closed discussions are marked and read-only.

If sending fails, your text stays. If it is unclear whether it arrived, the app says so and
checks first when you send it again, so nothing appears twice.

The **"Forum"** tile above your course list gathers the discussions of the current semester and of your
study groups, the latest activity first. **"Mine"** shows only discussions you have posted in, also
anonymously; **"Subscribed"** those you subscribed to in Stud.IP, directly or through their topic. Where a
course offers its forum on the web only, the app says so below the list.

On the **Latest** tab, "Add widget" lets you switch on **"New in the forums"**. It shows the three
discussions with the newest posts; unread ones carry a dot, a bold title and the number of unread posts.
Tapping a discussion opens it, tapping the rest of the widget opens the discussions of all courses.

The forum appears in the app only if your institution has switched it on. You can read it there from
Stud.IP 6.1 on, as far as your Stud.IP offers it to the app. Otherwise the app leads to the forum in the browser. New discussions, pictures and attachments are found there as well.

### Chat (Blubber)

The chat is **optional** and hidden at first. You switch it on on the **Latest** tab with
"Add widget", by showing the **"Blubber chats"** widget. Only then does the app fetch any chat
data. If your institution does not offer Blubber, the widget never appears.

#### The conversation list

The list follows the order you usually look in:

1. **Public channels**: visible to everyone at your institution. The institution-wide
   stream comes first. Below it are individual public channels someone opened inside that
   stream; when a channel has no name of its own, Stud.IP calls it "Blubber von …" plus the
   name of the person who opened it. That is **not** a chat with that person: everyone at
   your institution can read along and reply.
2. **Direct chats**: private conversations with individuals or small groups.
3. **Courses**: channels of your own courses, in the colour you gave the course.
4. **Institutes**: channels of institutes, usually read-only.

Unread messages show as a number on the right of the row. The widget on **Latest** only says
**that** something new is there, without a total: a total would mean asking the server in
the background.

Every row carries its kind as a word with an icon ("Public", "Direct chat", "Course",
"Institute"), so visibility never rests on colour alone. When you write in a public channel,
a line above the input says that everyone can read along.

#### Reading a conversation

Tap a row to open the channel. The app shows the newest messages first; **"Load older
messages"** at the top fetches the history. A divider marks where you stopped last time. If
you have been away for a while, a **gap** may sit between two messages; tapping it loads the
missing stretch.

While the channel is open the app asks for new messages regularly. **There are no push
notifications**: the chat stays quiet while the app is closed.

#### Writing

Write your message in the field at the bottom and tap Send. If it did not get through, it
stays with a warning and you can **send it again** or **discard** it. Nothing is lost
silently, and after a failure the app never posts the same message twice. Your own messages
can be **edited** or **deleted** with a long press; whether that is allowed is your Stud.IP
server's decision.

#### Starting a direct chat

The compose button at the bottom right lets you search for people and collect them. The chat
only comes into being **with your first message**. If you back out before that, no empty
chat is left behind. If a step fails, the next attempt continues where it stopped. Inside a
chat the menu at the top right lets you invite people under **Participants**, turn notifications on and off, or
**leave the chat**. Stud.IP does not allow removing anyone else.

#### Searching

In the list, the search field searches channel names and messages. Inside a channel, use
"Search this channel" from the menu; a hit jumps to the right place and loads the missing
stretch. The search runs on your institution's own server.

#### Pictures

Profile pictures and pictures in messages are only loaded **from your own institution's
server**. If a picture lives somewhere else you see a note instead, and you decide whether to
open it in the browser.

#### Your data

- Messages travel only between your device and your institution's Stud.IP server.
- A closed channel keeps the newest 50 messages plus everything you have not read; older
  ones are dropped locally and fetched again on demand.
- Your read position stays on the device.
- Chat messages are part of the data export and disappear when you sign out or delete all
  local data.

### Events & schedule

The **Schedule tab** has two views:

- **List**: upcoming sessions of your courses with time, topic, location and
  type, the next one on top and **Today** highlighted. The row at the end of the
  list, or the menu, adds the sessions of the last 30 days; **Jump to today** in
  the menu scrolls to today.
- **Schedule**: a semester's weekly timetable (Monday to Friday) with your
  courses' recurring dates and the personal entries you created in Stud.IP. It
  shows no dates; it applies to every week of the semester. Switch the semester
  with the picker at the top; the current one is preselected. Use the menu to save
  or print the timetable as a PDF.

**Calendar subscription:** the menu subscribes your events in your device's
calendar. Where your university offers this through `app-connect`, one action is
enough: the app fetches your personal key and hands the calendar to the system.
Otherwise the way leads through the publishing page in Stud.IP, whose address you
enter in the app.

The key is the whole access: whoever has it reads your events too, so do not pass
the feed on. The subscription also keeps running when you sign out of the app;
signing out only deletes the key in the app. You end the subscription in your
calendar. So that the old key stops working, reset it in the app (**Reset the key** in
the same sheet).

**Cancelled sessions:** sessions marked as cancelled in Stud.IP stay in the lists,
marked **Cancelled** (icon and word). They never count as the next session and do
not appear in the widget.

**Reminders:** under **Settings → Notifications & refresh → Sessions**, Stud.App can
remind you before each session of your courses, 10 minutes, 30 minutes or 1 hour
before. The notification names the course, the start and the room; a locked screen
only shows that a session starts soon. Reminders are created on the device, with no
server in between. They are planned for the next two weeks and renewed whenever your
sessions change; cancelled sessions get no reminder. Without permission to post
notifications the switch stays off. Signing out deletes all planned reminders.
When the device has been lying idle for a while, Android may delay a
notification. If the session has begun by then, it is left out.

### Announcements

Announcements are your university's and your courses' news. Open them from their
block in Latest; you can mark several as read at once.

---

### Settings

At the top is your profile. Below it, four pages open:

- **Appearance**: light, dark or like the device; the **colour scheme** (your
  university's by default when it names a colour, otherwise Aurora); the
  **low-barrier mode** with stronger contrast. The chosen scheme stays after you
  sign out.
- **Notifications & refresh**: background refresh, notifications about news in
  your courses and reminders before sessions.
- **Privacy**: the state of the notification and camera permissions and the
  privacy policy.
- **App language**: like the device, German, English or as in your Stud.IP profile.

The **quick access** follows: first your university's tiles (campus management,
library, canteen, support, IT help and website, as far as provided), then help &
guides, the Stud.App support and the Stud.App website.

Then come legal & data (privacy policy, imprint, accessibility, data export, delete
all local data), the people you hid, the account and **About** with version, author,
source code and licence.

**Data export:** from the data stored on the device the app builds a PDF to read or a JSON file,
which you save or pass on yourself.

---

### Notifications and background refresh

In **Settings** you can turn on **background refresh**. The app then checks your
university's Stud.IP for new content from time to time. With **notifications**
turned on it reports how much is new in your courses and in which ones, without any
content. A notification of its own tells you when you got a place in a course you watch. The check runs directly between your device and your university; Android
decides exactly when it runs.

---

### When something goes wrong

If a request fails because of an error in Stud.IP or in the app, **Something went
wrong** appears with the HTTP status, the error code and a reference. The reference
lets your university find the error in its log. Tap **Copy details** to pass them on,
or **Email support** if your university names an address; you send the e-mail
yourself.

The same error comes up at most every 15 minutes. While Stud.IP cannot be reached,
for example during maintenance, no notice appears; the stored content stays
readable.

---

### Cost

Stud.App is free. There are no purchases, no subscription, no ads and no extra
account: you sign in with your Stud.IP account only.

---

### Accessibility

Stud.App targets WCAG 2.2 Level AA. It supports TalkBack, large font sizes, high
contrast and reduced motion. **Settings** also has a dedicated accessibility
toggle for an extra-clear, reduced-effects mode.

---

### Protection against copied apps

Stud.App is free software: anyone may modify and share it. So that a modified or copied app
cannot pass itself off as Stud.App, your university can require the app to prove that it is
genuine. The app then creates a key in your device's security hardware when connecting, which
the device confirms itself (Key Attestation, without contacting Google), and signs every
renewal of its access with it. This protection requires the app from Google Play and an
unmodified operating system. It cannot be guaranteed for apps from other sources, such as
F-Droid or self-built, or on devices with a modified operating system, such as a custom ROM,
an unlocked bootloader or root access. Depending on your university's settings, such an app
may not be able to connect. Install Stud.App only from Google Play, and enter your login
details only on your university's sign-in page.

If the app says that your university requires an up-to-date Stud.App, update it through
Google Play and connect it again.

### Privacy

- You log in directly with your university; Stud.App never sees your password.
- Your data is cached **only on your device**.
- **No external trackers or ad SDKs.**
- The app talks to your university's Stud.IP. If your university offers the canteen menu, the app
  loads it from OpenMensa (openmensa.org), which receives your IP address and the canteen's
  identifier. Websites, maps and e-mails only open when you tap them.
- When connecting, signing in and fetching data, the app tells your university its
  version number, nothing about you or your device.
- **Settings** lets you delete all local data and log out at any time.
