# Wahl: Einrichtungshilfe (0.3)

## Steckbrief

1. Für: Menschen, die adb und Shizuku nicht kennen; nur das Handy, einmalig.
2. Aufgaben: verstehen, was jede Stufe zeigt; Verbrauch je App am Handy freischalten; bei einem Fehler weiterkommen.
3. Griff: eine Hand, Hauptknopf unten; Zurück geht eine Ebene hoch, der Stand bleibt.
4. Ohne Netz: Schritte lesbar; zum Laden von Shizuku und zum Koppeln braucht es Netz beziehungsweise WLAN.
5. Nicht: kein adb im Vordergrund, keine Root-Wege, kein automatisches Umschalten von Android-Einstellungen.

## Varianten

- `variante-a.png`, Assistent: setzt darauf, dass eine Sache je Bildschirm Laien am sichersten durchbringt.
- `variante-b.png`, Checkliste: setzt darauf, dass der ganze Weg auf einer Seite Orientierung und Wiedereinstieg gibt.
- `variante-c.png`, erst der Wunsch: setzt darauf, dass man nur einrichtet, was man haben will.
- `variante-a-dunkel.png`: A im dunklen Design.

## Erwartung und Wahl

A. Sie entspricht der Vorgabe „ein Schritt je Bildschirm, Metron hakt ab“ und lässt je Schritt Platz für Bild
und Warnung; B ist mit offenem Schritt schon voll. Der Kaltleser hätte C genommen (fragt in einfachen Worten,
zeigt am Ende, was wieder aus darf). Die Einstiegsfrage und der Schlussbildschirm von C ließen sich mit A verbinden.

Gewählt: **A**, Assistent, ein Schritt je Bildschirm (Frage enw-x0h, Antwort 2026-12-23). Antwort wörtlich:
„A: Assistent, ein Schritt je Bildschirm“. Ohne Begründung.

Annahme: Nach Schritt 6 kommt ein Schlussbildschirm, der sagt, was wieder aus darf (Inhalt aus C4).

## Offene Punkte

- **Nicht am Handy belegt:** dass Metron sich die Rechte über Shizuku selbst geben kann und dass sie Neustart
  und ausgeschaltetes Debugging überstehen. Die Entwürfe sagen es so; vor dem Bau prüfen.
- Android 17: Shizuku 13.6.0 stürzt laut einer Meldung ab dem zweiten Start beim WLAN-Debugging ab
  (Shizuku #2869). Trifft „Ändern aus Metron“ nach einem Neustart; Hilfe zu Schritt 5 braucht dann den Computerweg.
- Koppeln: Die Entwürfe lassen dich zwischen Shizuku, Metron und den Entwickleroptionen wechseln. Prüfen, ob
  Shizuku dabei weitersucht.
- Mitteilung von Metron mit den Koppelschritten (aus dem Kaltlesen): neu, braucht die Berechtigung für
  Mitteilungen. Ohne sie bliebe nur der geteilte Bildschirm.
- Beschriftungen am Gerät prüfen: „Über das Telefon“ und „Build-Nummer“ (deutscher Pixel-Weg nicht belegt),
  Shizukus „Kopplung“, „Start“, „Immer zulassen“ (aus dem aktuellen Quelltext, 13.6.0 kann abweichen),
  „Nutzungszugriff“.
- Marken: Der Xiaomi-Schalter gehört in Schritt 3 (nicht gezeichnet). Der deutsche Name des Schalters bei
  OPPO und OnePlus ist unbekannt; Samsungs „Auto Blocker“ ist nur für USB vermutet.
- Selbst prüfen kann Metron: Shizuku installiert, Entwickleroptionen an, Shizuku läuft, erlaubt, Rechte da.
  Debugging-Schalter und Kopplung bestätigt der Mensch.
- Nicht gezeichnet: Schritte 1, 3 und 5, Rückfrage vor dem Freischalten, Computerweg, Hilfe zu Schritt 2 bis 5,
  Schrift 200 %; dunkel nur A.
- Name der Stufe: „Verbrauch je App“ statt wie bisher „Tiefe Werte“.
