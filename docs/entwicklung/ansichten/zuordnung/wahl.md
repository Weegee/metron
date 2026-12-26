# Wahl: Apps, Android, Hardware und Rest

## Steckbrief

- Wer: Besitzer des Handys ohne Fachwissen, einhändig, einige Male pro Woche.
- Wofür: sehen, was den Akku leert, und ob es eine App, Android oder ein Bauteil ist.
- Hauptaufgaben: größten Verbraucher finden; verstehen, woraus ein Anteil besteht; vom Bauteil zur App und zurück.
- Zurück führt eine Ebene hoch; ohne „Verbrauch je App“ steht statt der Gruppen der Weg zur Einrichtung.
- Nicht: Verbrauch umrechnen, den Android keiner App zurechnet.

## Varianten

Beide zeigen dieselben erfundenen Zahlen (`entwurf/index.html?v=a`, `?v=b`).

| Variante | Setzt auf | Für | Gegen |
| --- | --- | --- | --- |
| A, `variante-a.png` | vier Karten in der Übersicht, jede mit Summe und Zeilen | jede Zeile sofort sichtbar, der Grund einen Tipp entfernt | lange Seite |
| B, `variante-b.png` | vier Gruppenzeilen, je Gruppe eine eigene Seite | Übersicht passt auf einen Bildschirm | ein Tipp mehr zu jeder App, eine Seitenart mehr |

Gewählt: **A**, weil sie die Gruppen genauso klar trennt wie B, aber die häufigste Aufgabe („welche App?“) ohne
zusätzlichen Tipp beantwortet. Die Wahl traf der Lauf selbst; so hatte es der Nutzer am 2026-12-26 vorgegeben.

## Bestandsliste

| Vorher | Nachher |
| --- | --- |
| Ring: Apps, Bildschirm, Mobilfunk, Android, Sonstiges | Ring: Apps, Android, Hardware, Nicht zuzuordnen; Bildschirm und Mobilfunk als Zeilen unter Hardware |
| Karte „Handy und Android“ | je eine Karte Android, Hardware, Nicht zuzuordnen, mit Summe |
| Android-System, Ruhezustand, Android-Dienste | Karte Android |
| Bildschirm, Mobilfunk, WLAN, Bluetooth, GPS | Karte Hardware |
| „Übrige Bauteile“ mit Liste auf der eigenen Seite | je Bauteil eine Zeile unter Hardware (Telefonate, Prozessor, Kamera ...); Arbeit von Android unter Android; unbekannte Namen unter Nicht zuzuordnen |
| Bauteile unter 0,05 % des Gesamtverbrauchs | keine Zeile, wie bei Apps; sie zählen in der Summe der Gruppe mit |
| „Nicht zugeordnet“ mit Rechnung | gleiche Seite, heißt jetzt „Von Android nicht erfasst“ |
| Detailseite: „Weitere Teile“ | entfällt: dieselben Werte stehen in der Übersicht und lasen sich wie Anteile am Teil |
| Detailseite: „Zusammengesetzt aus“ | „Wofür der Strom gebraucht wurde“ wie bei Apps, mit „% davon“; beim Bildschirm neu mit Always-on-Display |
| Wachhalten und Aufwecken auf jeder Systemseite | nur auf den Seiten unter Android |
| App-Seite: Anteil in der Werteliste | derselbe Wert ganz oben, mit mAh |
| Verlauf: Umschalter „System“ | Umschalter „Handy“ mit denselben drei Gruppen |
| - | neu: „Wer ... genutzt hat“ auf Hardwareseiten, von dort zur App; von den Teilen einer App zur Hardwareseite |

## Was Android nicht liefert

- Welche App den Bildschirm wie viel kosten ließ, zeigt Metron als Zeit, nicht als Anteil: Der Bildschirm zählt ganz
  unter Hardware.
- Android 14 und 15 teilen den Verbrauch einer App nicht nach Bauteilen auf. „Wer ... genutzt hat“ steht dort nur
  beim Bildschirm.
- Der Rest „Von Android nicht erfasst“ lässt sich keiner Gruppe zuordnen.

## Bezug der Prozentzahlen

Je Teil sind die Anteile auf den eigenen Verbrauch bezogen (geprüft in `Format.components`: Summe der eigenen Teile).
Übersicht und Verlauf nennen den Gesamtverbrauch, App- und Android-Seiten „der App“ und „davon“, TalkBack liest den
Bezug in jeder Zeile mit.

Gebaut: `gebaut.png` (Übersicht, App, Hardware, Android, neuer Schritt der Einführung), erfundene Zahlen.
Das Bild der Einführung nutzt einen zweiten Beispielstand, darum stehen dort 22 % statt 21 % bei Hardware.
