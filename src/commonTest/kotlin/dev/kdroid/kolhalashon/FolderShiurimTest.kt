package dev.kdroid.kolhalashon

import io.ktor.http.HttpMethod
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class FolderShiurimTest {
    /** A folder holding [total] shiurim, answering any FromRow/NumOfRows window over them. */
    private fun folderTransport(total: Int): FakeTransport = FakeTransport { call ->
        val body = Json.parseToJsonElement(call.body) as JsonObject
        val from = body["FromRow"]!!.jsonPrimitive.content.toInt()
        val size = body["NumOfRows"]!!.jsonPrimitive.content.toInt()
        val ids = (from until minOf(from + size, total))
        json(ids.joinToString(prefix = "[", postfix = "]") { """{"FileId":${2000 + it},"UserId":674}""" })
    }

    @Test
    fun postsTheFolderIdAsGeneralIdToTheNodeEndpoint() = runTest {
        val transport = FakeTransport { json("[]") }
        testClient(transport).use { it.shiurimUnderFolder(folderId = 123_977, fromRow = 48, rowsPerPage = 12) }
        val call = transport.calls.single()
        assertEquals(HttpMethod.Post, call.request.method)
        assertEquals(
            "https://srv.kolhalashon.com/api/Search/WebSite_GetShiurimUnderNode",
            call.request.url.toString(),
        )
        val body = Json.parseToJsonElement(call.body) as JsonObject
        assertEquals(123_977, body["GeneralID"]?.jsonPrimitive?.content?.toInt())
        assertEquals(48, body["FromRow"]?.jsonPrimitive?.content?.toInt())
        assertEquals(12, body["NumOfRows"]?.jsonPrimitive?.content?.toInt())
        assertEquals(7, body["SearchOrder"]?.jsonPrimitive?.content?.toInt())
    }

    @Test
    fun sendsTheSameSentinelsAsTheRavEndpoint() = runTest {
        val transport = FakeTransport { json("[]") }
        testClient(transport).use { it.shiurimUnderFolder(folderId = 123_977, language = ShiurLanguage.YIDDISH) }
        val body = Json.parseToJsonElement(transport.calls.single().body) as JsonObject
        // The requested language is a content filter and reaches LangID; PrefferedLanguage is the
        // user's display preference, which this library has none of, so it stays the sentinel.
        assertEquals(3, body["LangID"]?.jsonPrimitive?.content?.toInt())
        assertEquals(-1, body["PrefferedLanguage"]?.jsonPrimitive?.content?.toInt())
        listOf("QueryType", "MasechetID", "DafNo", "MoedID", "ParashaID").forEach { field ->
            assertEquals(-1, body[field]?.jsonPrimitive?.content?.toInt(), "$field should be the -1 sentinel")
        }
        assertEquals(99, body["FilterSwitch"]!!.jsonPrimitive.content.length)
    }

    @Test
    fun decodesAPageTheSameWayTheRavEndpointDoes() = runTest {
        val page = testClient(FakeTransport { json(Fixtures.ravShiurim) }).use {
            it.shiurimUnderFolder(folderId = 123_977, fromRow = 24, rowsPerPage = 3)
        }
        assertEquals(24, page.fromRow)
        assertEquals(3, page.rowsPerPage)
        assertEquals(27, page.nextFromRow)
        // The fixture's third row is deliberately malformed; it costs a row, not the page.
        assertEquals(2, page.items.size)
        assertEquals(1, page.skippedMalformed)
        assertEquals(42_740_657L, page.items.first().fileId)
        assertTrue(page.hasMore)
    }

    @Test
    fun walksEveryPageAndStopsOnAShortOne() = runTest {
        val transport = folderTransport(total = 25)
        val shiurim = testClient(transport).use { client ->
            client.allShiurimUnderFolder(folderId = 123_977, rowsPerPage = 10).toList()
        }
        assertEquals(25, shiurim.size)
        assertEquals(2000L, shiurim.first().fileId)
        assertEquals(2024L, shiurim.last().fileId)
        // Three full pages plus one short page ends the walk, with no count endpoint involved.
        assertEquals(3, transport.calls.size)
    }

    @Test
    fun isLazyAndHonoursTheStartingOffset() = runTest {
        val transport = folderTransport(total = 500)
        testClient(transport).use { client ->
            val flow = client.allShiurimUnderFolder(folderId = 123_977, fromRow = 100, rowsPerPage = 24)
            assertEquals(0, transport.calls.size, "a cold flow must not fetch before collection")
            val first = flow.take(1).toList().single()
            assertEquals(2100L, first.fileId)
            assertEquals(1, transport.calls.size)
        }
    }

    @Test
    fun cloudflareChallengeBecomesARateLimitError() = runTest {
        val failure = testClient(FakeTransport { cloudflareChallenge() }).use { client ->
            runCatching { client.shiurimUnderFolder(folderId = 123_977) }.exceptionOrNull()
        } ?: error("expected the call to fail")
        val rateLimited = assertIs<KolHalashonRateLimitedError>(failure)
        assertEquals(403, rateLimited.status)
        assertTrue(rateLimited.message!!.contains("folder=123977"))
    }
}
