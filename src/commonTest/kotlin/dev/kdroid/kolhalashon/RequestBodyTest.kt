package dev.kdroid.kolhalashon

import io.ktor.http.HttpMethod
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RequestBodyTest {
    private suspend fun bodyOf(query: ShiurQuery): JsonObject {
        val transport = FakeTransport { json("[]") }
        testClient(transport).use { it.ravShiurim(query) }
        return Json.parseToJsonElement(transport.calls.single().body) as JsonObject
    }

    @Test
    fun postsTheKnownGoodBody() = runTest {
        val body = bodyOf(ShiurQuery(ravId = 674))
        assertEquals(674, body["GeneralID"]?.jsonPrimitive?.content?.toInt())
        assertEquals(0, body["FromRow"]?.jsonPrimitive?.content?.toInt())
        assertEquals(24, body["NumOfRows"]?.jsonPrimitive?.content?.toInt())
        assertEquals(7, body["SearchOrder"]?.jsonPrimitive?.content?.toInt())
        assertEquals(false, body["EnglishDisplay"]?.jsonPrimitive?.content?.toBoolean())
        assertTrue(body["FiltersArray"]!!.jsonArray.isEmpty())
    }

    @Test
    fun fillsEverySentinelTheServerExpects() = runTest {
        val body = bodyOf(ShiurQuery(ravId = 674))
        val sentinels = listOf(
            "QueryType", "LangID", "MasechetID", "DafNo", "MasechetIDY", "DafNoY",
            "MasechetIDYOz", "DafNoYOz", "MoedID", "ParashaID", "PrefferedLanguage",
        )
        sentinels.forEach { field ->
            assertEquals(-1, body[field]?.jsonPrimitive?.content?.toInt(), "$field should be the -1 sentinel")
        }
    }

    @Test
    fun sendsNinetyNineOnesAsTheFacetMask() = runTest {
        val switch = bodyOf(ShiurQuery(ravId = 674))["FilterSwitch"]!!.jsonPrimitive.content
        assertEquals(99, switch.length)
        assertTrue(switch.all { it == '1' })
    }

    @Test
    fun paginationAndOrderReachTheWire() = runTest {
        val body = bodyOf(
            ShiurQuery(ravId = 42, fromRow = 96, rowsPerPage = 48, order = SearchOrder.DEFAULT),
        )
        assertEquals(42, body["GeneralID"]?.jsonPrimitive?.content?.toInt())
        assertEquals(96, body["FromRow"]?.jsonPrimitive?.content?.toInt())
        assertEquals(48, body["NumOfRows"]?.jsonPrimitive?.content?.toInt())
        assertEquals(-1, body["SearchOrder"]?.jsonPrimitive?.content?.toInt())
    }

    @Test
    fun languageGoesToLangIdAndLeavesPrefferedLanguagePinned() = runTest {
        val body = bodyOf(ShiurQuery(ravId = 674, language = ShiurLanguage.YIDDISH))
        assertEquals(3, body["LangID"]?.jsonPrimitive?.content?.toInt())
        assertEquals(-1, body["PrefferedLanguage"]?.jsonPrimitive?.content?.toInt())
    }

    @Test
    fun sendsTheHeadersTheApiInsistsOn() = runTest {
        val transport = FakeTransport { json("[]") }
        testClient(transport).use { it.ravShiurim(ShiurQuery(ravId = 674)) }
        val request = transport.calls.single().request
        assertEquals(HttpMethod.Post, request.method)
        assertEquals(
            "https://srv.kolhalashon.com/api/Search/WebSite_GetRavShiurim/",
            request.url.toString(),
        )
        assertTrue(request.headers["authorization-site-key"]!!.startsWith("Bearer "))
        assertEquals("https://www.kolhalashon.com", request.headers["Origin"])
        assertEquals("https://www.kolhalashon.com/", request.headers["Referer"])
        assertTrue(request.headers["User-Agent"]!!.contains("Mozilla/5.0"))
    }

    @Test
    fun regeneratesTheSiteKeyPerRequest() = runTest {
        val transport = FakeTransport { json("[]") }
        testClient(transport).use { client ->
            repeat(20) { client.ravShiurim(ShiurQuery(ravId = 674)) }
        }
        val keys = transport.calls.map { it.request.headers["authorization-site-key"] }.toSet()
        // A fixed key would collapse to one entry; the site rolls a fresh one every time.
        assertTrue(keys.size > 1, "expected the site key to vary across requests")
    }
}
