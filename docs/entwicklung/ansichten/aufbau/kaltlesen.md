# Kaltlesen: Aufbau der App (Variante C)

Frischer Helfer ohne Projektwissen, 2026-12-22 02:1x. Er sah nur die Bilder aus `make render`
(Start mit und ohne tiefe Werte, App-Detail, Zugang, Export; je Deutsch und Englisch, hell, 360 dp)
und die drei Hauptaufgaben. Danach kam ein Gang am echten Handy (voyager), siehe `wahl.md`.

## Gang (Helfer)

1. Was hat den Akku leergezogen: Start ansehen, einmal wischen bis zur Liste, oben steht die App mit dem
   größten Anteil; Antippen zeigt das Detail. 0 bis 1 Tipp, 1 bis 2 Wischer.
2. Läuft etwas im Hintergrund: die Hinweiskarten ganz oben, 0 Tipps; Detail mit 1 Tipp. Ohne tiefe Werte:
   gesperrte Zeile, Kopieren, Befehle am Computer (2 Tipps plus Computer).
3. Weitergeben: Export-Symbol, „Bericht (Markdown)“, Ziel im Teilen-Blatt. 3 Tipps.

Wörter, die man verstehen muss: Hintergrund, Vordergrunddienst, CPU, Wakelock, Weckalarme, Mobilfunk,
adb, Shizuku, Nutzungszugriff, Markdown, JSON.

## Blockiert

- Ohne tiefe Werte beantwortet die Liste Aufgabe 1 nicht (nur Zeit auf dem Bildschirm).
- Zugang: der adb-Weg nennt keine Voraussetzungen (USB-Debugging, Kabel, adb am Computer).
- Am Gerät (nicht vom Helfer): die größten Posten hießen nur `uid:NNNNN`. Android führt für diese UIDs
  nur eine Verbrauchsschätzung, ohne Paket und ohne Aktivität (vermutlich seit dem Laden entfernte Apps).

## Bremst

- Die Liste liegt unter Hinweisen, Zahl, Zeitleiste und Akku-Werten.
- Die Werte rechts in der Liste haben keine Überschrift; bei Nutzungszugriff wechselt ihre Bedeutung.
- Hinweiskarten zeigen nicht, dass sie antippbar sind; weitere Hinweise sind nicht erkennbar.
- Spuren ohne Legende; Hinweis „Tippe oder ziehe“ bleibt stehen.
- Export-Symbol ohne Beschriftung; im Export-Blatt fehlt der Zeitraum.
- adb-Befehle brechen im Berechtigungsnamen um.
- App-Detail: Zeilen mit „0 min“ sind Rauschen.

## Sieht falsch aus

- „2, zusammen 3 h 10 min“ bricht um; Anteil-Beschriftung zweizeilig.
- Beispielwerte: Hinweis 2 h 22 min CPU, Detail 2 h 18 min.
- Kurve im Detail kumuliert ohne Erklärung; Spurnamen klein; Achsen blass.
- „Ladezyklen 582 Zyklen“ doppelt.
- Zugang: rotes „fehlt“ wirkt alarmierend; Shizuku-Link schwach.
- Verben uneinheitlich (freischalten, erlauben, erteilen); „rechnet im Hintergrund“, „Wecker“, „Netz“,
  „Checkin“, „Seit dem Laden“ missverständlich; Englisch „computes in the background“ unnatürlich.

## Umgesetzt

- Liste: Zeile unter dem Umschalter sagt, was der Wert rechts ist („Wert rechts: Anteil am Verbrauch“
  oder „Zeit auf dem Bildschirm. Der Anteil braucht tiefe Werte.“). Die Antwort auf Aufgabe 1 ohne tiefe
  Werte bleibt gesperrt: so verlangt es die Vorgabe des Besitzers (ruhige gesperrte Zeile, zwei Wege).
- Zugang: Zeile „Dafür brauchst du: USB-Debugging …, das Handy per USB am Computer, adb auf dem Computer.“
- UIDs ohne Paket heißen „Entfernte oder unbekannte App (UID N)“ mit der Zeile „nur Schätzung von Android,
  keine Aktivität gemessen“.
- Hinweiskarten mit Pfeil; mehr als drei Hinweise: Knopf „N weitere Auffälligkeiten zeigen“.
- Export-Blatt nennt den Zeitraum („Zeitraum: seit gestern 22:40“).
- App-Detail: Zeilen unter einer Minute und Zähler 0 entfallen; Wakelocks als „2 (3 h 10 min)“.
- „Ladezyklen 582“; Zustand „fehlt“ neutral statt rot; Shizuku-Seite als umrandeter Knopf.
- Wörter: „freischalten“ durchgehend (nur der Nutzungszugriff heißt wie in Android „erlauben“),
  „ist im Hintergrund aktiv“, „Weckalarme“, Spur „Daten“, „Seit dem letzten Laden“, „Rohwerte“ statt
  „Checkin“; Englisch „is active in the background“.
- Beispielwerte der Bilder angeglichen (CPU 2 h 22 min).
- Zeitleiste mit nur einem Messpunkt (am Gerät gesehen): statt leerem Diagramm der Satz „Der Verlauf füllt
  sich in den nächsten Stunden.“

Zurückgestellt, mit Grund:
- Akku-Werte unter die Liste: Plan 010 legt sie für Variante C unter die Zeitleiste.
- Befehle als ein Block mit `&&` oder seitlich scrollend: der Umbruch nach Punkten hält jede Zeile lesbar,
  Kopieren nimmt die echten Befehle; seitliches Scrollen versteckte das unterscheidende Ende.
- Legende der Spuren, Achsenkontrast, Beschriftung des Export-Symbols: Material-Standard
  (onSurfaceVariant, Symbol mit Inhaltsbeschreibung); bei der Abnahme durch den Besitzer erneut ansehen.
- Erklärung der kumulierten Kurve: Überschrift „Anteil am Verbrauch seit dem letzten Laden“ sagt es.
