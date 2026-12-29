# Plain words: which app texts people without technical knowledge do not understand

State: 2026-12-28; applied to the app texts on 2026-12-29, the duels as recorded in [wahl.md](../entwicklung/ansichten/hilfe/wahl.md). Source: `app/src/main/res/values/strings.xml` and `values-de/strings.xml`. This is a list of
proposals as they were before the change. Facts follow [power-explained.md](power-explained.md): nothing is claimed
that Android does not measure, and estimates are called estimates.

## Rules for the new texts

1. Everyday words: the concrete thing instead of an abstract one ("the processor works", not "computing").
2. A technical term only in addition, never alone (the "Technical term" line of an explanation).
3. One thing has one name everywhere: ring, list, detail page, export.
4. "Estimate" wherever Android or Metron estimates.
5. No claim that something is harmless or wasteful beyond what the values show.

## Left to the user

These are decided in a form with A/B duels; the list below marks them **(duel)** and proposes no text for them.

| Duel | What | Keys that follow the answer |
| --- | --- | --- |
| Processor sentence | the apps' "computing" in a sentence | `no_cpu`, `rest_why_no_cpu`, `rest_compare_no_cpu`, `locked_deep_text`, `locked_app_values` |
| Processor label | the short label | `fact_cpu`, `lane_cpu`, `export_column_cpu`, `sheet_cpu_time`, `sheet_apps_cpu`, `advice_cause_cpu`, `row_cpu` |
| Kept awake | label | `lane_wakelock`, `component_wakelock`, `fact_wakelocks`, `advice_cause_wakelock` |
| Wake-up alarms | label | `fact_alarms`, `lane_alarms`, `export_column_wakeups` |
| Name of the rest | three names, three duels | `export_part_unattributed`, `group_unattributed`, every text that quotes the name |
| Explanation of the rest | the (i) text | `info_unattributed_meaning`, `rest_why`, `rest_why_no_cpu` |
| Top of a page: Screen, Mobile network, System UI | style of the explanation | the new explanation on every Android and Hardware page |
| Hint for bad reception | live hint | new string |

## The list

### One thing, two names

| Key | Problem | New German | New English |
| --- | --- | --- | --- |
| `group_unattributed`, `export_part_unattributed` | "Nicht zuzuordnen" (ring) and "Von Android nicht erfasst" (list, detail) are the same value (`SystemGroup.UNATTRIBUTED`) | one name **(duel)** | one name **(duel)** |
| `group_unattributed_note` | third wording for the same thing | der Untertitel `row_unattributed` | the subtitle `row_unattributed` |
| `row_unattributed` | "Gemessen minus Androids Schätzungen" is a formula | Was nach Androids Schätzungen übrig bleibt | What is left after Android's estimates |
| `row_foreground_service`, `fact_foreground_service`, `export_finding_long_foreground_service`, `advice_cause_service` | "Dauerbetrieb", "Vordergrunddienst", "Dienst" for one thing | läuft dauerhaft (mit Benachrichtigung) | runs all the time (with a notification) |
| `lane_cpu`, `component_cpu`, `fact_cpu`, `row_cpu` | "CPU", "Prozessor", "Prozessorzeit", "Rechenzeit" | one label **(duel)** | one label **(duel)** |

### Computing and the processor

| Key | Problem | New German | New English |
| --- | --- | --- | --- |
| `no_cpu` | "das Rechnen der Apps": nobody knows what that is | **(duel)** | **(duel)** |
| `rest_harmless` | too strong when Android gives no processor value: an app that keeps the processor busy can partly be in the rest | Dahinter steckt keine zusätzliche, versteckte App. Eine App, die den Prozessor viel arbeiten lässt, kann aber zum Teil darin stecken. (nur ohne Prozessorwert) | There is no extra, hidden app behind it. An app that keeps the processor very busy can partly be in it. (only without a processor value) |
| `finding_background_cpu`, `export_finding_background_cpu` | "%2$s CPU" | %1$s lässt den Prozessor im Hintergrund arbeiten: %2$s seit %3$s. | %1$s keeps the processor working in the background: %2$s since %3$s. |
| `info_cpu`, `info_timeline_cpu`, `sheet_cpu_height`, `sheet_top_core` | "Kerne" without saying what they are | Der Prozessor hat mehrere Teile, die gleichzeitig arbeiten können (Kerne). Deshalb kann hier mehr Zeit stehen, als vergangen ist. | The processor has several parts that can work at the same time (cores). So the time here can be longer than the time that passed. |
| `advice_limit_cpu` | "Rechenzeit" | Grenzwert: Der Prozessor arbeitet %1$s und %2$s des Tages für die App, mehr als doppelt so lang, wie sie zu sehen ist. | Limit: the processor works for the app for %1$s and %2$s of the day, more than twice as long as it is on screen. |

### Kept awake, alarms, jobs

| Key | Problem | New German | New English |
| --- | --- | --- | --- |
| `export_finding_stuck_wakelock`, `export_finding_long_wakelocks`, `export_column_wakelocks` | "Wakelock" | App hält das Handy lange am Stück wach; App hält das Handy oft wach; Handy wachgehalten | app keeps the phone awake for a long stretch; app often keeps the phone awake; kept the phone awake |
| `component_wakelock`, `lane_wakelock`, `fact_wakelocks` | "Wachhalten": who is kept awake, and by whom? | **(duel)** | **(duel)** |
| `fact_alarms`, `lane_alarms` | "Weckalarme" sounds like the alarm clock | **(duel)** | **(duel)** |
| `info_alarms` | "Wecker" reads as the user's alarm clock | Wie oft die App das ruhende Handy zu einer selbst festgelegten Zeit aufgeweckt hat. Das ist nicht dein Wecker: Der Bildschirm bleibt meist dunkel. | How often the app woke the resting phone at a time it had set itself. This is not your alarm clock: the screen mostly stays dark. |
| `fact_jobs`, `export_finding_frequent_jobs`, `advice_cause_jobs` | "Hintergrundaufgaben" says nothing | Kleine Arbeiten ohne dein Zutun | Small tasks done on their own |
| `finding_frequent_jobs`, `advice_limit_jobs` | the same | %1$s erledigt %2$s-mal pro Stunde von selbst kleine Arbeiten, etwa Abgleichen. | %1$s does small tasks on its own %2$s times an hour, such as syncing. |
| `advice_cause_wakeups`, `export_column_wakeups` | "Wecken": whom? | Handy aufgeweckt | Woke the phone |
| `system_kernel_wakelocks` | fine as it is | (bleibt) | (stays) |
| `wake_sleep_delay` | "Warten vor dem Einschlafen" | Kurze Wartezeit, bevor das Handy ruht | Short wait before the phone rests |
| `wake_timer`, `info_wake_timer` | "Zeitgeber" | Geplanter Zeitpunkt | Planned time |
| `wake_aborted`, `wake_aborted_by` | "Einschlafen abgebrochen" is fine with the reason | (bleibt) | (stays) |
| `wake_battery_gauge` | "Akku-Messung" | Der Akku hat sich gemeldet | The battery reported something |

### Mobile network, Wi-Fi, standby

| Key | Problem | New German | New English |
| --- | --- | --- | --- |
| `fact_radio_share` | "Funk aktiv, von der Zeit am Akku" | Mobilfunk war beschäftigt | Mobile network was busy |
| `info_radio_share`, `info_cell_active` | "aktiv", "Übertragung" | So lange hat das Handy über das Mobilfunknetz gefunkt oder auf mehr gewartet. Nach jedem Senden bleibt der Funk noch einige Sekunden an. | How long the phone was using the mobile network or waiting for more. After each transfer the radio stays on for a few seconds. |
| `finding_modem_active`, `export_finding_modem_active`, `findings_rule_modem` | "aktiv bei Bildschirm aus" | Auch bei dunklem Bildschirm hat das Handy mindestens %2$s der Zeit über das Mobilfunknetz gefunkt. | Even with the screen off, the phone used the mobile network at least %2$s of the time. |
| `export_part_idle`, `component_idle` | "Ruhezustand", "Standby" | Handy in Ruhe (Bildschirm aus) | Phone at rest (screen off) |
| `info_apps_system` | "Funk", "Bauteile", "Ruhezustand" in one long sentence chain | Apps: alles mit Symbol oder von dir installiert. Android: was ohne Symbol läuft, auch wenn das Handy ruht. Hardware: was Bildschirm, Mobilfunk, WLAN und andere Teile zusätzlich gebraucht haben. | Apps: everything with an icon or installed by you. Android: what runs without an icon, also while the phone rests. Hardware: what screen, mobile network, Wi-Fi and other parts used on top. |

### Names from Android's inside

| Key | Problem | New German | New English |
| --- | --- | --- | --- |
| `component_system_services` | "Arbeit von Android für Apps" is vague | Was Android für Apps erledigt | Work Android does for apps |
| `fact_packages`, `info_packages` | "Pakete", "Nutzer-ID" | Gehört zusammen: Diese Apps zählt Android als eine. | Belong together: Android counts these apps as one. |
| `app_sandbox_unknown`, `info_name_sandbox` | "App-Sandbox" | Abgeschotteter Teil einer App | Walled-off part of an app |
| `app_isolated`, `info_name_isolated` | "Isolierter Prozess" | Abgeschotteter Helfer | Walled-off helper |
| `failure_service_error`, `failure_io`, `failure_parse` | "Dienstfehler", "Lesefehler", "unbekanntes Format" | Android hat nicht geantwortet; Lesen hat nicht geklappt; Android antwortet anders als erwartet | Android did not answer; reading failed; Android answered differently than expected |
| `system_raw_hint` | fine, but long | Diese Namen kommen direkt von Android. Metron kann sie nicht erklären. | These names come straight from Android. Metron cannot explain them. |

### Shares, charts, hints

| Key | Problem | New German | New English |
| --- | --- | --- | --- |
| `hardware_share_note` | "In diesem Anteil fehlt …" | Nicht mitgezählt: was Apps und Android dabei verbraucht haben. Das steht bei ihnen. | Not counted here: what apps and Android used in doing so. That stands with them. |
| `timeline_hint` | "Balkenzeile" | Tippe oder ziehe über die Balken, um eine Zeit auszuwählen. Tippe auf einen Namen oder die Linie für mehr. | Tap or drag across the bars to pick a time. Tap a name or the line for more. |
| `timeline_charging` | "Hinterlegt" | Grau unterlegt: am Ladegerät | Shaded: on the charger |
| `export_finding_line`, `advice_limit_*` | "Schwelle", "Grenzwert" | auffällig ab %4$s | stands out from %4$s |
| `export_source_derived` | "aus belegten Fällen abgeleitet" | von Metron selbst festgelegt | set by Metron itself |
| `advice_basis_weeks`, `advice_basis_days` | "mittlere Woche", "mittlerer Wert" | Normal ist, was bei dir in den letzten Wochen typisch war. | Normal is what was typical for you in the last weeks. |
| `advice_unrestricted`, `advice_unrestricted_reason` | "Akku-Optimierung ausgenommen" | Android bremst %1$s nicht, und die App arbeitet meist, ohne dass du sie siehst. | Android does not hold %1$s back, and the app mostly works without you seeing it. |
| `export_sheet_raw`, `export_sheet_raw_text` | "batterystats" | Rohdaten von Android (für Fachleute) | Raw data from Android (for experts) |
| `export_sheet_json_text` | "Skripte" | Zum Weiterverarbeiten in anderen Programmen | For further processing in other programs |
| `setup_keep_title`, `setup_keep_text`, `setup_keep_give` | "Leserechte", "feste Rechte" | Dauerhaft lesen erlauben? | Allow reading for good? |

## Further places with the same words

| Key | Problem | New German | New English |
| --- | --- | --- | --- |
| `sheet_radio_active`, `advice_cause_radio` | "Mobilfunk aktiv": busy with what? | Mobilfunk war beschäftigt | Mobile network was busy |
| `sheet_cell_height` | "Mobilfunk war aktiv" | Je höher ein Balken, desto länger hat das Handy in diesem Abschnitt das Mobilfunknetz genutzt. Das ist die Zeit, nicht der Verbrauch. | The taller a bar, the longer the phone used the mobile network in that section. This is time, not power used. |
| `android_system_note` | "Ruhezustand" | Auch Android selbst braucht Strom. Was seine Dienste und das ruhende Handy verbrauchen, steht im Überblick einzeln. | Android itself needs power too. What its services and the resting phone use has rows of its own in the overview. |
| `app_sandbox` | "(Sandbox)" | %1$s (abgeschotteter Teil) | %1$s (walled-off part) |
| `row_active` | "aktiv" | %1$s in Betrieb | %1$s in use |
| `list_empty` | "aktiv" | In diesem Zeitraum hat keine App etwas getan. | No app did anything in this period. |
| `advice_unused` | "aktiv" | %1$s war 4 Wochen nicht auf dem Bildschirm, hat aber trotzdem gearbeitet | %1$s was not on screen for 4 weeks, but still did work |
| `advice_more_background` | "so aktiv" | %1$s arbeitet %2$s-mal so viel wie sonst | %1$s works %2$s times as much as usual |
| `info_timeline_bars` | "aktiv"; the two scale sentences stay | Die Balken zeigen, wie lange etwas in jedem Abschnitt lief. Halbe Höhe heißt: die Hälfte dieser Zeit. Ein Abschnitt reicht von einer Auslesung zur nächsten. | The bars show how long something ran in each section. Half the height means half of that time. A section reaches from one reading to the next. |
| `info_timeline_not_power` | "aktiv"; stands below `info_timeline_bars` in the same explanation (`ui/Explain.kt`) | Ein hoher Balken heißt: lief lange. Er heißt nicht: viel Strom. | A tall bar means it ran for long. It does not mean much power. |
| `row_awake`, `fact_longest_wakelock`, `info_longest_wakelock` | "wachgehalten" | folgt dem Duell "Kept awake" | follows the "Kept awake" duel |
| `info_timeline_relative` | "Weckalarme" | folgt dem Duell "Wake-up alarms" | follows the "Wake-up alarms" duel |
| `hardware_no_share` | "rechnet … zu" | Android zählt diesen Verbrauch ganz bei den Apps und bei sich selbst. Darum hat „%1$s“ im Überblick keine eigene Zeile. | Android counts all of this use with the apps and itself. That is why “%1$s” has no row of its own in the overview. |
| `no_cpu_unattributed` | quotes the name of the rest | folgt dem Namens-Duell | follows the name duels |
| `export_unattributed_sum` | quotes the name; "keine versteckte App" is too strong without a processor value, as in `rest_harmless` | name from the duels, then the `rest_harmless` wording | name from the duels, then the `rest_harmless` wording |

## Kept on purpose

- Words that Android or Shizuku show on screen (`fix_label_*`, `setup_name_*`, `tip_label_*`): the person has to
  find exactly these words.
- "Fachbegriff" lines (`term_*`, `info_*_term`): the technical term stands there in addition, as rule 2 asks.
- `mAh` and `°C`: units on the battery page, explained by their (i).
- "Debug-Log": meant for reporting a fault; its row already says what it does.
