package com.usediver.push

/**
 * What a Diver campaign notification carries in its data: which campaign it
 * was, and the link it opens, if any.
 *
 * @property uri The app link the campaign was composed with — one of the
 * app's own deeplinks — or null for a notification that just opens the app.
 * A string rather than an `android.net.Uri`, which this library does not
 * see; `Uri.parse(it)` at the call site.
 */
public data class DiverCampaignTap(val campaignId: String, val uri: String?) {
    public companion object {
        /**
         * Reads a notification's data, as `RemoteMessage.data` or the
         * launching intent's extras hand it over. Null when this is not a
         * Diver campaign: a message from somewhere else is somebody else's
         * to handle.
         */
        @JvmStatic
        public fun parse(data: Map<String, String?>?): DiverCampaignTap? {
            val campaignId = data?.get("campaignId")?.takeIf { it.isNotEmpty() } ?: return null
            return DiverCampaignTap(campaignId, data["uri"]?.takeIf { it.isNotEmpty() })
        }
    }
}
