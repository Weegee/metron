# Wahl: Startsymbol

- Gewählt: Variante 2, „Auge über einer Batterie“ (Frage g7yyc7, Antwort 2026-12-22 00:19).
- Grund aus der Antwort: „2: Auge über einer Batterie“; keine weitere Änderung gewünscht.
- Gebaut: `app/src/main/res/drawable/ic_launcher_foreground.xml` und `ic_launcher_monochrome.xml` aus
  `entwurf/symbol-2.svg`, Hintergrund `#1C1B1F`, Zeichen `#FF91AF` wie Fructus.
- Nach dem Kaltlesen etwas kräftiger: Augenstrich 6,4, Pupille 7, größere Batteriefüllung, 0,5 dp tiefer
  (siehe `kaltlesen.md`).
- Prüfung: `check.py` der Hausrichtlinie 8 PASS; Bilder mit `make render` unter `app/build/outputs/roborazzi/icon-*.png`.

## Gang

1. Symbol finden: ein Blick auf den Startbildschirm; dunkle Fläche mit rosa Auge und Batterie. 1 Schritt, keine Wörter.
2. Klein und einfarbig erkennen: bei 48 px bleiben Auge (Umriss mit Pupille) und Batterie (Kappe, Umriss,
   Füllung) getrennt sichtbar, auch im Themen-Symbol hell und dunkel. 1 Schritt, keine Wörter.
