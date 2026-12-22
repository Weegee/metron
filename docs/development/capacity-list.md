# The list of capacities when new

Battery health compares what the battery holds today with what it held when new. Metron carries that second value for
common phones in `app/src/main/assets/capacity_when_new.csv`, so that only owners of rarer phones have to enter it.
Nothing is looked up online.

## Which value counts

1. What the person entered. It can be changed or taken back at any time, also for a phone in the list.
2. The list, found by `Build.DEVICE` and `Build.MODEL` together.
3. What the phone's power profile names, unless it is a placeholder.

The list does not count when Android or Metron measures more than 1.1 times its value: that battery is another variant.

## Add or correct a phone

1. Edit `tools/capacity-when-new/capacities.csv`: maker, name, mAh, source.
2. Take the *typical* capacity, as data sheets print it, from the maker's own page and give its address.
3. Leave `mah` empty when the capacity differs by region under one name. That keeps the phone out of the list.
   Many makers sell phones above 5000 mAh with a smaller battery in Europe. Of those makers, a value above 5000 needs
   the same figure on a European page and on one from outside Europe.
4. Download Google Play's [list of supported devices](https://storage.googleapis.com/play_public/supported_devices.csv).
5. Run `tools/build-capacity-table.py supported_devices.csv`. It names every phone it could not find.

Chinese models, and Indian ones of Xiaomi, stay out: they often carry another battery under the same name.

## Sources

Makers' own pages, and the values makers give for Google's
[Android Enterprise device directory](https://androidenterprisepartners.withgoogle.com/devices/). On 2026-12-22, all
65 phones that the LineageOS device files also describe had the same value there. One more differed by region and was
left out.

The makers' pages were compared by region the same day. Three values were wrong in the directory and are corrected
from the pages (vivo X300 FE, OPPO A60, OnePlus Open). Every phone above 5000 mAh without proof for two regions was
taken out; for Xiaomi and Motorola that is nearly all of them, as their pages could not be read.

A second check the same evening took out three more: realme 14x 5G and Note 70T, where realme's pages for one country
name 6000 mAh and the directory says 5000 and 4025, and the moto g54 5G, reported with 6000 mAh in India. Phones up to
5000 mAh are otherwise checked only in samples.
