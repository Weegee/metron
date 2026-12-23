# Roadmap

What Metron will learn next, in this order. There are no dates, and plans can change. What is already in a release
is in the [changelog](CHANGELOG.md).

## 0.1: see what drains the battery

| Version | Goal | State |
| --- | --- | --- |
| 0.1.0, 0.1.1 | Overview since the last charge, warnings about hidden drain, export | released |
| 0.1.2 | Correct shares, fresh values, clear explanations | released |
| 0.1.3 | Four pages, with a start page that shows at a glance where the power went; right shares after charging | released |

**Known problem in 0.1.0 and 0.1.1:** the share of the drain per app can be wrong. Time on the charger is counted
too, and the screen, mobile network, Wi-Fi and GPS are counted twice. 0.1.2 fixes this: please update.

**Known problem up to 0.1.2:** shares can still be too high after charging, and access through Shizuku does not work.
0.1.3 fixes both.

0.1.2 also brought:

- new values when you return to Metron or pull down, with the time of the last update
- a clear difference between services that still run and services that have ended
- app icons, and colours with a fixed meaning
- an explanation behind an (i) for each value, in everyday words
- battery health on every phone that has a charge counter; you may have to enter the capacity when new once

## 0.2: say what helps

Released as 0.2.0. Recommendations that fit the cause Metron measured, from fixed rules and what is normal on your
phone. Each one names the number it rests on. No language model decides.

For that, Metron keeps daily values: two years unless you choose otherwise, with the storage they need next to the choice.

## 0.3: fix it from Metron

Released as 0.3.0. A recommendation opens the fitting settings page. With Shizuku, Metron restricts an app's battery use
or data in the background after you confirm, and takes each change back. A setup guide leads to every level of access.

## 0.4: general advice that fits your phone

Released as 0.4.0. Advice for the whole phone, such as screen brightness or refresh rate, only where your own use shows
that it helps, with an estimate where a measurement shows one. What is not proven says so, and Metron measures on your
phone whether it helped. An app's page shows the recommendations for that app.

## 0.5: find your way

Released as 0.5.0. A short tour shows the main places on first start, and the settings show it again.

## What stays

- No internet permission: your data stays on the phone unless you export it.
- Useful without any special access; more access only adds detail.

## Version numbers

Metron follows [Semantic Versioning](https://semver.org/). Until 1.0.0, a new middle number (0.2, 0.3) brings a new
ability, and a new last number (0.1.2) brings fixes and improvements to what is there.

Ideas and bugs: [open an issue](https://github.com/Weegee/metron/issues).
