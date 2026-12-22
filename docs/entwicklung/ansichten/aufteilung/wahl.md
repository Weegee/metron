# Wahl: Aufteilung in Seiten und vergrößertes Diagramm

## Aufteilung

- Gewählt: Variante C, „Leiste unten mit vier Seiten“ (Überblick, Verlauf, Hinweise, Akku), Entwürfe
  `variante-c.png` und `entwurf/`, dazu `../start-2/variante-c.png` (Frage hfs-nyx, Antwort 2026-12-22).
- Antwort wörtlich: „C, aber das Symbol für Einstellungen sollte deutlich erkennbar sein (ein Zahnrad o. Ä.,
  nicht die Sonne in den Renders). Noch dazu wäre ein Banner oder ein Red Dot bei "Hinweise" gut, wenn es neue
  oder aktive Hinweise gibt. Orientiere dich dafür am p94-hig oder am iOS HIG.“

## Vergrößertes Diagramm

- Gewählt: Blatt von unten, Entwurf `diagramm.png` (Eintrag k9e-9y3).
- Antwort wörtlich: „Blatt von unten, wenn die Inhalte der eigenen Seite durch nach unten scrollen ebenfalls
  sichtbar werden können“.

## Gebaut

- Überblick: Ring „Akkuverbrauch“ (Wunsch vom 2026-12-22, vorher „Wohin der Strom ging“) mit Rest in der Mitte und Legende, darunter Apps, darunter Handy und
  Android. Verlauf: Zeitleiste mit Auswahl, darunter die Liste mit dem Umschalter Apps | System.
  Hinweise: Karten mit „Ausblenden“ (bis zum Neubeginn seit dem Laden) und „Ist in Ordnung“ (dauerhaft),
  darunter „In Ordnung“ mit „Wieder melden“. Akku: Zustand, Ladezyklen, Temperatur, Kapazität.
- Zahnrad oben rechts auf allen vier Seiten: Zugang, Kapazität ab Werk, Exportieren.
- Markierung an „Hinweise“: Material-3-Badge mit der Zahl der offenen Hinweise, ohne offene keine.
- Blatt: öffnet halb, lässt sich hochziehen; Diagramm, was die Höhe heißt, Zahlen, darunter die Apps.
- Abweichungen von den Zeichnungen: Symbole der Leiste selbst gezeichnet; die Spurnamen tragen einen Pfeil
  und sind 48 dp hoch, die Spuren stehen deshalb weiter auseinander.

## Gang

Auf den Bildern aus `make render` (Deutsch, hell, 360 dp), nicht am Handy.

1. „Was hat meinen Akku seit dem letzten Laden leergezogen?“
   App öffnen (1): Ring und Apps stehen auf dem Überblick. Für das Warum die App antippen (2). 1 bis 2
   Schritte. Wörter: Anteil am Verbrauch, Hintergrund, Mobilfunk.
2. „Läuft etwas im Hintergrund, das mir die Akku-Seite nicht zeigt?“
   Die Zahl an der Glocke ist ohne Schritt zu sehen; „Hinweise“ (1), Karte antippen (2).
3. „Wann war der Mobilfunk so lange aktiv, und welche App war das?“
   „Verlauf“ (1), „Mobilfunk“ antippen (2), hochscrollen bis zu den Apps (3).
4. „Ich will die Auswertung weitergeben.“
   „Verlauf“ (1), Export-Symbol (2), „Bericht (Markdown)“ (3), Ziel im Teilen-Blatt (4). 4 Schritte, vorher 3.
