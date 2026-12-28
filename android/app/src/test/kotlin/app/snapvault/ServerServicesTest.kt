package app.snapvault

import app.snapvault.core.Field
import app.snapvault.core.ShotKind
import app.snapvault.data.Digests
import app.snapvault.data.LimitException
import app.snapvault.data.RefusedException
import app.snapvault.data.ServerServices
import app.snapvault.data.VaultException
import app.snapvault.data.deviceId
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ServerServicesTest {
    private val server = MockWebServer()
    private val phone = deviceId(RuntimeEnvironment.getApplication())
    private val api by lazy { ServerServices(server.url("/").toString().trimEnd('/'), phone, { "play-token" }) { "proof of $it" } }
    private fun ask() = runBlocking { api.analyse("Seat 14C", ShotKind.FLIGHT, START, old = false) }

    @After
    fun stop() = server.shutdown()

    @Test
    fun sendsTheTextWithProofForExactlyThisRequest() {
        server.enqueue(MockResponse().setBody("""{"kind":"task","fields":{"name":"Send the lease","asked_by":"Sam","date":null},"unsure":["asked_by"]}"""))
        val answer = ask()
        assertEquals(ShotKind.TASK, answer.kind)
        assertEquals(mapOf(Field.NAME to "Send the lease", Field.ASKED_BY to "Sam", Field.DATE to null), answer.fields)
        assertEquals(setOf(Field.ASKED_BY), answer.unsure)

        val request = server.takeRequest()
        val body = request.body.readByteArray()
        assertEquals("/api/screenshots/analyze", request.path)
        assertEquals("proof of ${Digests.requestHash(body)}", request.getHeader("X-Integrity-Token"))
        val json = JSONObject(String(body))
        assertTrue(json.getString("deviceId").matches(Regex("[0-9a-f]{64}")))
        assertEquals("play-token", json.getString("purchaseToken"))
        assertEquals("2026-12-28", json.getString("taken"))
        assertFalse(json.getBoolean("old"))
    }

    @Test
    fun tellsALimitFromATextThatCannotBeRead() {
        server.enqueue(MockResponse().setResponseCode(429).setBody("""{"error":"More on January 1."}"""))
        assertEquals("More on January 1.", assertThrows(LimitException::class.java) { ask() }.message)
        server.enqueue(MockResponse().setResponseCode(422).setBody("""{"error":"No."}"""))
        assertThrows(RefusedException::class.java) { ask() }
        server.enqueue(MockResponse().setBody("""{"kind":"boat","fields":{},"unsure":[]}"""))
        assertThrows(VaultException::class.java) { ask() }
    }
}
