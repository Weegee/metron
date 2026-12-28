# Metron einrichten

[English](../grant-access.md)

Nach dem Einrichten zeigt Metron, welche App deinen Akku leert, und warum. Du machst das einmal, direkt am Handy, meist
ohne Computer. Jede Stufe kommt zur vorigen dazu:

| Stufe | Was du siehst | Was es kostet |
| --- | --- | --- |
| **Grundwerte** | Akkustand, Strom, Temperatur | nichts |
| **Zeit je App** | wie lange jede App lief und wie viele Daten sie nutzte | 1 Schalter |
| **Verbrauch je App** | welche App wie viel Akku nimmt und warum | 6 Schritte, einmal |
| **Ändern aus Metron** | du schränkst Apps aus Metron im Hintergrund ein | Debugging bleibt an, Shizuku muss laufen |

<img src="../images/setup/de/1_levels.jpg" alt="Seite Einrichten mit den vier Stufen und dem Knopf Verbrauch je App freischalten" width="270">

## Vorher wissen

- Du brauchst WLAN und etwa 10 Minuten (geschätzt), als Hauptnutzer des Handys.
- [Shizuku](https://shizuku.rikka.app/) ist eine kostenlose App, die Metron Rechte weitergibt, für die man sonst einen
  Computer braucht.
- Debugging ist Androids Zugang für Entwickler: Solange es an ist, kann ein Computer, dem du es erlaubst, auf das Handy
  zugreifen.
- Manche Banking-Apps starten nicht, solange Debugging an ist. Nach dem Einrichten darf es wieder aus.
- Android 17: Shizuku 13.6.0 kann ab dem zweiten Start abstürzen. Richte dann [mit einem Computer](#mit-einem-computer)
  ein. Das schränkt nach einem Neustart auch **Ändern aus Metron** ein.

## Zeit je App

1. Tippe in Metron auf das Zahnrad, dann auf **Einrichten**, dann auf **Nutzungszugriff erlauben**.
2. Schalte Metron in der Liste ein und geh zurück.

## Verbrauch je App, am Handy

Tippe in Metron auf das Zahnrad, dann auf **Einrichten**, dann auf **Verbrauch je App freischalten**. Jeder Bildschirm
ist ein Schritt, und Erledigtes wird übersprungen. Wo Metron das Ergebnis nicht sehen kann, tippst du auf
**Erledigt, weiter**.
Die sechs Schritte geben auch den Zugriff für **Zeit je App**, du musst ihn nicht vorher einrichten.

1. **Shizuku installieren:** Tippe auf **Shizuku-Seite öffnen**, dann auf **Google Play** (ohne Play Store: auf
   **GitHub Release** und dort auf die Datei, die auf .apk endet). Installiere die App und komm zurück.

2. **Entwickleroptionen freischalten:** Tippe auf **„Über das Telefon“ öffnen**, dann ganz unten siebenmal auf
   **Build-Nummer**. Gib deine PIN ein, falls Android fragt, und komm zurück.

   <img src="../images/setup/de/2_options.jpg" alt="Schritt 2 mit dem Hinweis zu Banking-Apps, der Zeile Build-Nummer und dem Knopf Über das Telefon öffnen" width="270">

3. **Debugging einschalten:** Tippe auf **Entwickleroptionen öffnen**, schalte **USB-Debugging** ein und, mit WLAN
   verbunden, gleich darunter **Debugging über WLAN**. Erlaube es für dieses Netzwerk und komm zurück.

   <img src="../images/setup/de/3_debugging.jpg" alt="Schritt 3 mit dem Stand beider Schalter und dem Knopf Entwickleroptionen öffnen" width="270">

4. **Shizuku koppeln:** Arbeite die neun Zeilen auf diesem Bildschirm von oben nach unten ab; sie führen zu
   **Kopplung** in Shizuku, dann zu **Debugging über WLAN** und **Gerät über einen Kopplungscode koppeln** in den
   Entwickleroptionen. Tippe die sechs Ziffern in die Mitteilung von Shizuku, sende sie ab und tippe in Metron auf
   **Gekoppelt, weiter**.

   <img src="../images/setup/de/4_pairing.jpg" alt="Schritt 4 mit neun Zeilen und einem Beispiel der Mitteilung von Shizuku mit dem Feld für den Code" width="270">

5. **Shizuku starten:** Tippe auf **Shizuku öffnen**, dort bei **Über Wireless-Debugging starten** auf **Start**.
   Warte, bis oben **Shizuku läuft** steht, und komm zurück.

6. **Metron freischalten:** Tippe auf **Freischalten …**, dann auf **Immer zulassen**, wenn Shizuku fragt. Tippe
   danach auf **Dauerhaft erlauben**, damit die Werte auch ohne Shizuku bleiben.

   <img src="../images/setup/de/5_unlock.jpg" alt="Schritt 6 mit dem Knopf Freischalten" width="270">

## Danach

Tippe auf der Seite **Fertig** auf **Verbrauch ansehen**. Auf der Seite **Überblick** steht in der Liste **Apps** unter
dem Ring **Akkuverbrauch** oben die App, die am meisten verbraucht. Tippe auf eine App und lies **Wofür der Strom
gebraucht wurde**.

Anteile gibt es nur im Akkubetrieb: Sie erscheinen nach mindestens 15 Minuten ohne Ladegerät, sobald etwas Akku
verbraucht ist.

- **Darf aus:** USB-Debugging, Debugging über WLAN und die Entwickleroptionen (beim Xiaomi samt **USB-Debugging
  (Sicherheitseinstellungen)**) sowie die Erlaubnis deines Browsers, Apps zu installieren. Die Werte bleiben, auch nach
  einem Neustart.
- **Darf weg:** Shizuku, wenn du **Ändern aus Metron** nicht willst.
- **Bleibt an:** **Zeit je App**.
- **Für Ändern aus Metron:** Tippe auf der Seite **Einrichten** auf **Ändern aus Metron einrichten**. Behalte Shizuku und
  Debugging und starte Shizuku nach jedem Neustart neu.

<img src="../images/setup/de/6_done.jpg" alt="Seite Fertig: Debugging darf wieder aus, und was das Einschränken von Apps braucht" width="270">

## Klappt nicht?

| Wenn | Dann |
| --- | --- |
| Android die Installation von Shizuku blockiert | Erlaube deinem Browser, Apps zu installieren, wenn Android fragt. |
| beim Tippen auf die Build-Nummer nichts passiert | Tippe zügig siebenmal hintereinander. Eine Meldung zählt mit. |
| Metron die Schalter aus Schritt 2 und 3 nicht sieht | Android verrät Apps nicht, ob sie an sind. Sieh selbst nach und tippe auf **Erledigt, weiter**. |
| **Debugging über WLAN** wieder ausgeht | Es braucht WLAN und geht beim Wechsel des Netzes aus. Schalte es wieder ein. |
| Shizuku keine Mitteilung zeigt | Erlaube Shizuku Mitteilungen und tippe dort noch einmal auf **Kopplung**. |
| Shizuku nichts findet und du ein VPN nutzt | Schalte in den VPN-Einstellungen von Android **Verbindungen ohne VPN blockieren** aus, bis Shizuku läuft, oder nimm einen Computer. |
| das Koppeln fehlschlägt | Jeder Code gilt einmal. Schließ das Fenster mit dem Code und öffne es neu. |
| Shizuku ohne Ende sucht | Schalte **Debugging über WLAN** aus und ein, dann noch einmal **Start**. |
| Shizuku wieder koppeln will | Tippe in Metron auf **Klappt nicht?**, dann auf **Noch einmal koppeln**. |
| Shizuku sich schließt (Android 17) | Ab dem zweiten Start kann es abstürzen ([Shizuku-Fehler 2869](https://github.com/RikkaApps/Shizuku/issues/2869)). Nimm einen Computer. |
| Shizuku von selbst aufhört | Erlaube ihm, im Hintergrund zu laufen (**Klappt nicht?**, **Akku-Seite von Shizuku öffnen**), und lass Debugging bis zum Ende an. |
| Shizuku nicht fragt oder das Freischalten fehlschlägt | Tippe in Shizuku auf **Start**, dann wieder auf **Freischalten …**. Startet es nicht, schalte **Debugging über WLAN** aus und ein. |
| Shizuku Metron nicht erlaubt hat | Öffne Shizuku und erlaube Metron bei den autorisierten Apps. |
| du ein Samsung-Handy hast | Tippe in Schritt 2 auf **Softwareinformationen**, dann siebenmal auf **Build-Nummer**. |
| du ein Xiaomi-Handy hast | Tippe in Schritt 2 auf **OS-Version** (älter: **MIUI-Version**). Schalte in Schritt 3 auch **USB-Debugging (Sicherheitseinstellungen)** ein; dafür kann ein Xiaomi-Konto nötig sein. |
| sich in die Mitteilung nichts tippen lässt (Xiaomi) | Stell den Benachrichtigungsstil in den Einstellungen auf **Android**. |
| du ein OPPO- oder OnePlus-Handy hast | Schalte in den Entwickleroptionen **Permission monitoring** aus, falls es da ist (auf Deutsch kann es anders heißen). |

## Mit einem Computer

Tippe in Metron auf das Zahnrad, dann auf **Einrichten**, dann auf **Stattdessen mit einem Computer**.

1. Schalte am Handy die Entwickleroptionen und **USB-Debugging** ein; **So geht das** führt dorthin.
2. Lade am Computer die [SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) für dein
   System und entpacke sie.
3. Öffne den entpackten Ordner `platform-tools`. Unter Windows tippst du `cmd` in die Adresszeile und drückst Enter;
   auf Mac oder Linux öffnest du dort ein Terminal.
4. Schließ das Handy per Kabel an und bestätige am Handy **USB-Debugging zulassen?**.
5. Füge diese vier Zeilen ein und drücke Enter. **Senden** und **Kopieren** in Metron bringen sie auf den Computer.

   ```sh
   adb shell pm grant de.wg.metron android.permission.DUMP
   adb shell pm grant de.wg.metron android.permission.BATTERY_STATS
   adb shell pm grant de.wg.metron android.permission.PACKAGE_USAGE_STATS
   adb shell pm grant de.wg.metron android.permission.INTERACT_ACROSS_USERS
   ```

6. Komm zu Metron zurück. Es prüft das selbst.

| Wenn | Dann |
| --- | --- |
| `adb` nicht gefunden wird | Schreib auf Mac oder Linux `./adb` statt `adb`, in der PowerShell `.\adb`. |
| Windows das Handy nicht erkennt | Installier den [Treiber des Herstellers](https://developer.android.com/studio/run/oem-usb). |
| ein Samsung-Handy die Befehle blockiert | Schalte **Auto Blocker** in den Einstellungen solange aus. |

Zum Ändern aus Metron lässt sich auch Shizuku vom Computer starten: Tippe in Shizuku auf **Befehl anzeigen** und füge
die Zeile in dasselbe Terminal ein.

## Zurücknehmen

Nimm zuerst unter **Hinweise › Befolgt** die Einstellungen zurück, die Metron geändert hat. Deinstalliere dann Metron,
oder entzieh die Rechte vom Computer aus:

```sh
adb shell pm revoke de.wg.metron android.permission.DUMP
adb shell pm revoke de.wg.metron android.permission.BATTERY_STATS
adb shell pm revoke de.wg.metron android.permission.PACKAGE_USAGE_STATS
adb shell pm revoke de.wg.metron android.permission.INTERACT_ACROSS_USERS
```

Den Nutzungszugriff schaltest du in den Android-Einstellungen aus.

Metron erklärt `QUERY_ALL_PACKAGES`, um Name und Symbol jeder App in der Liste zu zeigen. Es hat keine
Internetberechtigung: Die Werte bleiben auf dem Handy, bis du sie exportierst. In Schritt 4 zeigt es die Schritte als
Mitteilung, die nach dem Schritt verschwindet, spätestens nach 15 Minuten.
