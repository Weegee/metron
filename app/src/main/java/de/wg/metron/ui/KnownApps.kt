// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

/**
 * Names of widespread apps by package, for a package Android names that is not installed and that Metron never saw.
 * These are product names and are not translated.
 */
object KnownApps {
    fun name(packageName: String): String? = names[packageName]

    private val names = mapOf(
        "com.amazon.mShop.android.shopping" to "Amazon Shopping",
        "com.android.chrome" to "Chrome",
        "com.android.vending" to "Google Play Store",
        "com.discord" to "Discord",
        "com.duolingo" to "Duolingo",
        "com.facebook.katana" to "Facebook",
        "com.facebook.orca" to "Messenger",
        "com.google.android.apps.maps" to "Google Maps",
        "com.google.android.apps.photos" to "Google Photos",
        "com.google.android.apps.youtube.music" to "YouTube Music",
        "com.google.android.gm" to "Gmail",
        "com.google.android.gms" to "Google Play services",
        "com.google.android.youtube" to "YouTube",
        "com.instagram.android" to "Instagram",
        "com.microsoft.teams" to "Microsoft Teams",
        "com.netflix.mediaclient" to "Netflix",
        "com.paypal.android.p2pmobile" to "PayPal",
        "com.reddit.frontpage" to "Reddit",
        "com.snapchat.android" to "Snapchat",
        "com.spotify.music" to "Spotify",
        "com.twitter.android" to "X",
        "com.whatsapp" to "WhatsApp",
        "com.zhiliaoapp.musically" to "TikTok",
        "io.element.android.x" to "Element X",
        "org.mozilla.firefox" to "Firefox",
        "org.telegram.messenger" to "Telegram",
        "org.thoughtcrime.securesms" to "Signal",
        "us.zoom.videomeetings" to "Zoom",
    )
}
