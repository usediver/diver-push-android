package com.usediver.push

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Answers [status] with [body] and keeps every request it saw. */
private class Recording(val status: Int = 204, val body: String = "") : Transport {
    val requests = mutableListOf<TransportRequest>()

    override fun send(request: TransportRequest): TransportResponse {
        requests += request
        return TransportResponse(status, body)
    }

    val only: TransportRequest get() = requests.single()
}

// Unconfined, so a test's requests are recorded by the time the call returns.
private fun push(server: Recording, key: String = "pk_test") =
    DiverPush(appKey = key, orgId = "org-1", appId = "app-1", transport = server, dispatcher = Dispatchers.Unconfined)

class KeyTest {
    @Test
    fun `must be the public one, a CI secret does not ship in an app`() {
        val refused = assertFailsWith<IllegalArgumentException> { push(Recording(), key = "dk_secret") }
        assertTrue("CI key" in refused.message!!)
        push(Recording(), key = "pk_fine")
    }

    @Test
    fun `is presented as a bearer token on every call`() = runTest {
        val server = Recording()
        push(server).unregister("u1")
        assertEquals("Bearer pk_test", server.only.headers["Authorization"])
    }
}

class RegisterTest {
    @Test
    fun `posts one token entry to the app, in the server's shape`() = runTest {
        val server = Recording()
        push(server).register(externalId = "u1", token = "fcm-token", platform = DiverPushPlatform.ANDROID, tags = listOf("pro", "da"))
        val request = server.only
        assertEquals("POST", request.method)
        assertEquals("https://api.usediver.com/organizations/org-1/apps/app-1/push/tokens", request.url)
        assertEquals("application/json", request.headers["Content-Type"])
        assertEquals("""{"tokens":[{"externalId":"u1","token":"fcm-token","platform":"android","tags":["pro","da"]}]}""", request.body)
    }

    @Test
    fun `is for Android unless told otherwise`() = runTest {
        val server = Recording()
        push(server).register(externalId = "u1", token = "t")
        assertTrue(""""platform":"android"""" in server.only.body!!)
    }

    @Test
    fun `escapes what it writes`() = runTest {
        val server = Recording()
        push(server).register(externalId = "he said \"hi\"\n", token = "t\\x", tags = listOf("a,b"))
        assertEquals(
            """{"tokens":[{"externalId":"he said \"hi\"\n","token":"t\\x","platform":"android","tags":["a,b"]}]}""",
            server.only.body,
        )
    }

    @Test
    fun `honours another base URL, with or without a trailing slash`() = runTest {
        val server = Recording()
        val push = DiverPush("pk_test", "o", "a", baseUrl = "https://api-dev.usediver.com/", transport = server, dispatcher = Dispatchers.Unconfined)
        push.register(externalId = "u1", token = "t")
        assertEquals("https://api-dev.usediver.com/organizations/o/apps/a/push/tokens", server.only.url)
    }

    @Test
    fun `surfaces the server's refusal as an exception with its sentence`() = runTest {
        val server = Recording(403, "An app key can only register push tokens and report opens.")
        val refused = assertFailsWith<DiverPushException> { push(server).register(externalId = "u1", token = "t") }
        assertEquals(403, refused.statusCode)
        assertTrue("app key" in refused.message!!)
    }
}

class UnregisterTest {
    @Test
    fun `deletes the token by external id, escaped`() = runTest {
        val server = Recording()
        push(server).unregister("user one/two")
        assertEquals("DELETE", server.only.method)
        assertEquals("https://api.usediver.com/organizations/org-1/apps/app-1/push/tokens/user%20one%2Ftwo", server.only.url)
        assertNull(server.only.body)
    }

    @Test
    fun `is quiet about a token that was never registered`() = runTest {
        val server = Recording(404, "No such token")
        push(server).unregister("ghost")
    }
}

class ReportOpenTest {
    @Test
    fun `posts the external id to the campaign`() = runTest {
        val server = Recording()
        push(server).reportOpen(campaignId = "c1", externalId = "u1")
        assertTrue(server.only.url.endsWith("/push/campaigns/c1/opens"))
        assertEquals("""{"externalId":"u1"}""", server.only.body)
    }

    @Test
    fun `throws for a campaign that was never sent`() = runTest {
        val server = Recording(409, "That campaign has not been sent")
        val refused = assertFailsWith<DiverPushException> { push(server).reportOpen("c1", "u1") }
        assertEquals(409, refused.statusCode)
    }
}

class CampaignTapTest {
    @Test
    fun `reads the campaign and its link`() {
        assertEquals(DiverCampaignTap("c1", "shop://sale"), DiverCampaignTap.parse(mapOf("campaignId" to "c1", "uri" to "shop://sale")))
    }

    @Test
    fun `is null for a notification that is not a campaign`() {
        assertNull(DiverCampaignTap.parse(mapOf("uri" to "shop://sale")))
        assertNull(DiverCampaignTap.parse(mapOf("campaignId" to "")))
        assertNull(DiverCampaignTap.parse(emptyMap()))
        assertNull(DiverCampaignTap.parse(null))
        // The link-delivery protocol Diver's own app speaks is not a campaign either.
        assertNull(DiverCampaignTap.parse(mapOf("version" to "1", "uri" to "diver://x")))
    }

    @Test
    fun `keeps the campaign when the link is missing or empty`() {
        assertNull(DiverCampaignTap.parse(mapOf("campaignId" to "c1"))?.uri)
        assertNull(DiverCampaignTap.parse(mapOf("campaignId" to "c1", "uri" to ""))?.uri)
        assertNull(DiverCampaignTap.parse(mapOf("campaignId" to "c1", "uri" to null))?.uri)
        assertEquals("c1", DiverCampaignTap.parse(mapOf("campaignId" to "c1", "uri" to null))?.campaignId)
    }
}

class HandleTapTest {
    @Test
    fun `reports the open and answers the link`() = runTest {
        val server = Recording()
        val uri = push(server).handleTap(mapOf("campaignId" to "c1", "uri" to "shop://sale"), externalId = "u1")
        assertEquals("shop://sale", uri)
        assertTrue(server.only.url.endsWith("/campaigns/c1/opens"))
    }

    @Test
    fun `leaves another sender's notification alone`() = runTest {
        val server = Recording()
        assertNull(push(server).handleTap(mapOf("foo" to "bar"), externalId = "u1"))
        assertTrue(server.requests.isEmpty())
    }

    @Test
    fun `still answers the link when the report fails, and says so`() = runTest {
        val server = Recording(500, "boom")
        var seen: Throwable? = null
        val uri = push(server).handleTap(mapOf("campaignId" to "c1", "uri" to "shop://sale"), externalId = "u1") { seen = it }
        assertEquals("shop://sale", uri)
        assertTrue(seen is DiverPushException)
    }

    @Test
    fun `answers null for a campaign that just opens the app`() = runTest {
        val server = Recording()
        assertNull(push(server).handleTap(mapOf("campaignId" to "c1"), externalId = "u1"))
        assertEquals(1, server.requests.size)
    }
}
