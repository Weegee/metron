# Wahl: Aufbau der App

- Gewählt: Variante C, „Zeitleiste wie Battery Historian“ (Frage rxt8bk, Antwort 2026-12-22 00:18).
- Grund aus der Antwort: „C, aber eine Aufteilung zwischen Apps und System finde ich dennoch super“.
- Gebaut: Startansicht mit Hinweisen, Akkustand, Zeitleiste seit dem letzten Laden (Spuren Bildschirm,
  Mobilfunk, CPU, GPS; Tippen oder Ziehen wählt einen Abschnitt), Akku-Werte, darunter die Liste mit dem
  Umschalter Apps | System. App-Detail mit eigener Zeitleiste (Anteil, CPU, Wakelock, Daten, Weckalarme)
  und Werten; System-Detail; Zugang und Export als Blätter über der Ansicht.
- Abweichungen von der Zeichnung: keine Spur Bluetooth (der Checkin liefert keine Bluetooth-Zeit je
  Schritt); Akku-Werte unter der Zeitleiste, wie Plan 010 es für C vorsieht.

## Gang

Auf den Bildern aus `make render` (Deutsch, hell, 360 dp) und am Handy (siehe unten).

1. „Was hat meinen Akku seit dem letzten Laden leergezogen?“
   App öffnen (1), einmal wischen bis „Seit dem letzten Laden“ (2): die Liste ist nach Anteil sortiert,
   die Zeile darüber sagt „Wert rechts: Anteil am Verbrauch“. Für das Warum die App antippen (3).
   2 bis 3 Schritte. Wörter: Anteil am Verbrauch, Hintergrund, Bildschirm, Vordergrunddienst.
   Ohne tiefe Werte: Liste nach Zeit auf dem Bildschirm, die gesperrte Zeile nennt, was fehlt.
2. „Läuft etwas im Hintergrund, das mir die Akku-Seite nicht zeigt?“
   App öffnen (1): die Hinweise stehen ganz oben („LibrePods ist im Hintergrund aktiv: 2 h 22 min CPU
   seit 06:37.“). Hinweis antippen öffnet das Detail mit CPU, Wakelock und Weckalarmen (2).
   1 bis 2 Schritte. Wörter: CPU, Wakelock, Weckalarme, Mobilfunk.
   Ohne tiefe Werte: gesperrte Zeile (2), Kopieren (3), Befehle am Computer ausführen (4), zurück (5).
3. „Ich will die Auswertung weitergeben.“
   Export-Symbol (1), „Bericht (Markdown)“ (2), Ziel im Teilen-Blatt (3). 3 Schritte.
   Wörter: Markdown, JSON, Rohwerte; der Satz „Der Export enthält die Namen deiner Apps.“ steht davor.

## Am Handy

Siehe Abschnitt „Gerät“ im Nachtrag zu Plan 010 in claude-post; Bildschirmfotos vom Handy kommen nicht
ins Repository (sie zeigen die Apps des Besitzers).
