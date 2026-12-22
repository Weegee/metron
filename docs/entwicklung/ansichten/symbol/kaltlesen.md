# Kaltlesen: Startsymbol

Stand 2026-12-22. Ein frischer Helfer bekam nur die gerenderten Bilder (192 px rund und eckig, 48 px,
Themen-Symbol hell und dunkel) und die zwei Hauptaufgaben: das Symbol auf dem Startbildschirm finden;
es klein und einfarbig wiedererkennen. Er las es als „Auge über einer Batterie“.

## Blockiert

Nichts.

## Bremst

- Bei 48 px wirkt der Umriss des Auges dünn, die Pupille klein, die Füllung der Batterie geht fast verloren.
- Auge und Batterie stehen als zwei Formen übereinander; „schaut auf die Batterie“ ist nur angedeutet.
  Vorschlag des Helfers: die Batterie ins Auge setzen.

## Sieht falsch aus

- Bei 48 px ein leichter Saum an den rosa Linien auf dem dunklen Grund.
- Im Themen-Symbol wirkt die Batteriefüllung schwerer als das dünne Auge.
- In der runden Maske sitzt das Zeichen eng am Rand.

## Umgesetzt

- Auge: Strich 5,6 auf 6,4, Pupille Radius 6,2 auf 7; Batteriefüllung 13 x 10,5 auf 14,5 x 12,75.
  Damit sind Auge und Füllung bei 48 px kräftiger, und Auge und Füllung wirken gleich schwer. Erledigt.
- Das Zeichen sitzt 0,5 dp tiefer, damit der Schwerpunkt nach dem stärkeren Auge wieder unter 2 dp
  von der Mitte liegt (`check.py`: 1,7 dp). Erledigt.
- Batterie im Auge: nicht umgesetzt. Das ist die Variante 3 (und ähnlich 1), die der Besitzer nicht
  gewählt hat; er hat sich für „Auge über einer Batterie“ entschieden (g7yyc7).
- Rand der runden Maske: nicht geändert. `check.py` meldet die ganze Marke in der 66-dp-Zone (PASS),
  das Bild zeigt nichts abgeschnitten.
- Saum bei 48 px: kommt aus der Kantenglättung der Vorschau; der stärkere Strich mildert ihn.
