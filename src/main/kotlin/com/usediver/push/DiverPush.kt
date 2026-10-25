package com.usediver.push

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder

/**
 * The Diver Push client for one app.
 *
 * Three calls, over the app's public key: [register] a token, [unregister]
 * it, and [reportOpen] a tap. [handleTap] wraps the last one for the places
 * Firebase hands you a tapped notification.
 *
 * The key is public on purpose — it ships inside your build — and can do
 * nothing but these three things for this one app. Keep your `dk_` CI keys
 * out of the app; the constructor refuses one.
 *
 * Every call suspends and does its I/O on [dispatcher], so it is safe from
 * the main thread.
 */
public class DiverPush(
    public val appKey: String,
    public val orgId: String,
    public val appId: String,
    baseUrl: String = DEFAULT_BASE_URL,
    private val transport: Transport = HttpUrlConnectionTransport(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    public val baseUrl: String = baseUrl.trimEnd('/')

    init {
        require(appKey.startsWith("pk_")) {
            "Diver Push takes the app key (pk_…) minted in the push console. " +
                "A CI key (dk_…) is a server secret and must not ship in an app."
        }
    }

    /**
     * Registers this install's push [token] under [externalId]: your own id
     * for the user or the install, and what you report opens with later.
     *
     * Call it once you hold a token, and again every time FCM refreshes it
     * (`FirebaseMessagingService.onNewToken`): the same [externalId]
     * replaces its entry, so re-registering is always safe. [tags] are what
     * campaigns target; a tag cannot contain a comma.
     */
    public suspend fun register(
        externalId: String,
        token: String,
        platform: DiverPushPlatform = DiverPushPlatform.ANDROID,
        tags: List<String> = emptyList(),
    ) {
        val entry = mapOf("externalId" to externalId, "token" to token, "platform" to platform.wireName, "tags" to tags)
        send("POST", "/tokens", Json.obj("tokens" to listOf(entry)))
    }

    /**
     * Forgets [externalId]'s token, so the next campaign does not reach a
     * device nobody is signed in on. Call it on sign-out. Forgetting a token
     * that was never registered is not an error.
     */
    public suspend fun unregister(externalId: String) {
        send("DELETE", "/tokens/${escape(externalId)}", quiet = setOf(404))
    }

    /**
     * Reports that [externalId] tapped the notification for [campaignId].
     *
     * Counted once per recipient per campaign, so reporting twice — a second
     * tap, a retried call — changes nothing. Throws a 409
     * [DiverPushException] for a campaign that has not been sent, which only
     * a forged notification could produce.
     */
    public suspend fun reportOpen(campaignId: String, externalId: String) {
        send("POST", "/campaigns/${escape(campaignId)}/opens", Json.obj("externalId" to externalId))
    }

    /**
     * The tap handler. Hand it the tapped notification's data:
     * `RemoteMessage.data` when the app was in the foreground, or the
     * launching activity's `intent.extras` — FCM copies the data keys there
     * when the system tray showed the notification.
     *
     * Answers null when the notification is not a Diver campaign, so your
     * other notifications fall through untouched. Otherwise it reports the
     * open and answers the link the campaign carried, for you to open — or
     * null for a campaign that just opens the app.
     *
     * Reporting is best effort: the user is waiting on the link, so a report
     * that fails (offline, mostly) is handed to [onError] and the link is
     * still answered. Nothing throws out of here.
     */
    public suspend fun handleTap(
        data: Map<String, String?>?,
        externalId: String,
        onError: ((Throwable) -> Unit)? = null,
    ): String? {
        val tap = DiverCampaignTap.parse(data) ?: return null
        try {
            reportOpen(tap.campaignId, externalId)
        } catch (e: Exception) {
            onError?.invoke(e)
        }
        return tap.uri
    }

    private fun escape(segment: String): String =
        // URLEncoder is for forms: it writes a space as '+', which a path reads as a plus.
        URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

    private suspend fun send(method: String, path: String, body: String? = null, quiet: Set<Int> = emptySet()) {
        val request = TransportRequest(
            method = method,
            url = "$baseUrl/organizations/${escape(orgId)}/apps/${escape(appId)}/push$path",
            headers = mapOf("Authorization" to "Bearer $appKey", "Content-Type" to "application/json"),
            body = body,
        )
        val response = withContext(dispatcher) { transport.send(request) }
        if (response.statusCode in 200..299 || response.statusCode in quiet) return
        val text = response.body.trim()
        throw DiverPushException(response.statusCode, text.ifEmpty { "Request failed" })
    }

    public companion object {
        /** The deployed Diver API. Pass `https://api-dev.usediver.com` for the staging stack. */
        public const val DEFAULT_BASE_URL: String = "https://api.usediver.com"
    }
}
