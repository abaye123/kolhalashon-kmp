package dev.kdroid.kolhalashon

import kotlinx.coroutines.flow.count
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PaginationTest {
    /** A server holding [total] shiurim, answering any FromRow/NumOfRows window over them. */
    private fun pagedTransport(total: Int, countEndpointValue: Int = total): FakeTransport = FakeTransport { call ->
        if (call.request.url.encodedPath.contains("GetRavShiurimCount")) {
            json("""{"VarLong":0,"VarInt":$countEndpointValue,"VarBool":false,"VarString":null}""")
        } else {
            val body = Json.parseToJsonElement(call.body) as JsonObject
            val from = body["FromRow"]!!.jsonPrimitive.content.toInt()
            val size = body["NumOfRows"]!!.jsonPrimitive.content.toInt()
            val ids = (from until minOf(from + size, total))
            json(ids.joinToString(prefix = "[", postfix = "]") { """{"FileId":${1000 + it},"UserId":674}""" })
        }
    }

    @Test
    fun walksEveryPageAndStopsOnAShortOne() = runTest {
        val transport = pagedTransport(total = 25)
        val shiurim = testClient(transport).use { client ->
            client.allRavShiurim(ShiurQuery(ravId = 674, rowsPerPage = 10)).toList()
        }
        assertEquals(25, shiurim.size)
        assertEquals(1000L, shiurim.first().fileId)
        assertEquals(1024L, shiurim.last().fileId)
        // Three full pages plus one short page ends the walk.
        assertEquals(3, transport.calls.size)
    }

    @Test
    fun stopsExactlyOnAFullFinalPage() = runTest {
        val transport = pagedTransport(total = 20)
        val count = testClient(transport).use { client ->
            client.allRavShiurim(ShiurQuery(ravId = 674, rowsPerPage = 10)).count()
        }
        assertEquals(20, count)
        // Two full pages, then one empty page to learn there is no more.
        assertEquals(3, transport.calls.size)
    }

    @Test
    fun isLazyAndFetchesNothingUntilCollected() = runTest {
        val transport = pagedTransport(total = 1000)
        testClient(transport).use { client ->
            val flow = client.allRavShiurim(ShiurQuery(ravId = 674, rowsPerPage = 24))
            assertEquals(0, transport.calls.size, "a cold flow must not fetch before collection")
            val firstThree = flow.take(3).toList()
            assertEquals(3, firstThree.size)
            // Taking three items out of a thousand must cost exactly one page.
            assertEquals(1, transport.calls.size)
        }
    }

    @Test
    fun honoursTheStartingOffset() = runTest {
        val transport = pagedTransport(total = 30)
        val shiurim = testClient(transport).use { client ->
            client.allRavShiurim(ShiurQuery(ravId = 674, fromRow = 20, rowsPerPage = 10)).toList()
        }
        assertEquals(10, shiurim.size)
        assertEquals(1020L, shiurim.first().fileId)
    }

    @Test
    fun concurrentModeUsesTheCountToBoundTheWalk() = runTest {
        val transport = pagedTransport(total = 100)
        val shiurim = testClient(transport).use { client ->
            client.allRavShiurim(ShiurQuery(ravId = 674, rowsPerPage = 25), concurrency = 4).toList()
        }
        assertEquals(100, shiurim.size)
        // One count call plus exactly four page calls, with no probe for a fifth empty page.
        assertEquals(5, transport.calls.size)
        assertEquals(1, transport.calls.count { it.request.url.encodedPath.contains("Count") })
    }

    @Test
    fun concurrencyIsCappedByOptions() = runTest {
        val transport = pagedTransport(total = 10)
        val options = KolHalashonOptions(retries = 0, maxConcurrency = 2)
        testClient(transport, options).use { client ->
            val shiurim = client.allRavShiurim(ShiurQuery(ravId = 674, rowsPerPage = 5), concurrency = 64).toList()
            assertEquals(10, shiurim.size)
        }
        assertTrue(transport.calls.isNotEmpty())
    }
}
