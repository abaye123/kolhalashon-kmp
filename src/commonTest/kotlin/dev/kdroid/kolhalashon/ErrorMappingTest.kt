package dev.kdroid.kolhalashon

import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ErrorMappingTest {
    private suspend fun failureOf(transport: FakeTransport, options: KolHalashonOptions = KolHalashonOptions(retries = 0)): Throwable =
        testClient(transport, options).use { client ->
            runCatching { client.ravShiurim(ShiurQuery(ravId = 674)) }.exceptionOrNull()
        } ?: error("expected the call to fail")

    @Test
    fun cloudflareChallengeBecomesItsOwnErrorNotAnAuthFailure() = runTest {
        val failure = failureOf(FakeTransport { cloudflareChallenge() })
        val rateLimited = assertIs<KolHalashonRateLimitedError>(failure)
        assertEquals(403, rateLimited.status)
        assertTrue(rateLimited.message!!.contains("Cloudflare"))
        assertTrue(rateLimited.message!!.contains("back off"))
        assertTrue(rateLimited.message!!.contains("rav=674"))
    }

    @Test
    fun challengeIsDetectedEvenWithoutTheMarkerHeader() = runTest {
        val failure = failureOf(FakeTransport { cloudflareChallenge(withMarkerHeader = false) })
        assertIs<KolHalashonRateLimitedError>(failure)
    }

    @Test
    fun aChallengeIsNeverRetried() = runTest {
        val transport = FakeTransport { cloudflareChallenge() }
        // Retries are on, and a GET would normally be retried; a challenge must still cost one request.
        val client = testClient(transport, KolHalashonOptions(retries = 3))
        val failure = client.use { runCatching { it.ravShiurimCount(674) }.exceptionOrNull() }
        assertIs<KolHalashonRateLimitedError>(failure)
        assertEquals(1, transport.calls.size)
    }

    @Test
    fun aGenuineForbiddenStaysAnHttpError() = runTest {
        val failure = failureOf(
            FakeTransport { json("""{"Message":"forbidden"}""", HttpStatusCode.Forbidden) },
        )
        val http = assertIs<KolHalashonHttpError>(failure)
        assertEquals(403, http.status)
        assertTrue(http.bodyExcerpt.contains("forbidden"))
    }

    @Test
    fun notFoundHasItsOwnType() = runTest {
        val failure = failureOf(FakeTransport { respondError(HttpStatusCode.NotFound) })
        val notFound = assertIs<KolHalashonNotFoundError>(failure)
        assertTrue(notFound.message!!.contains("rav=674"))
    }

    @Test
    fun serverErrorsAreRetriedOnGetAndThenReported() = runTest {
        val transport = FakeTransport { respondError(HttpStatusCode.InternalServerError) }
        val client = testClient(transport, KolHalashonOptions(retries = 2))
        val failure = client.use { runCatching { it.ravShiurimCount(674) }.exceptionOrNull() }
        val http = assertIs<KolHalashonHttpError>(failure)
        assertEquals(500, http.status)
        assertEquals(3, transport.calls.size, "one attempt plus two retries")
    }

    @Test
    fun serverErrorsAreNotRetriedOnPost() = runTest {
        val transport = FakeTransport { respondError(HttpStatusCode.InternalServerError) }
        failureOf(transport, KolHalashonOptions(retries = 2))
        assertEquals(1, transport.calls.size, "a search POST is not treated as idempotent")
    }

    @Test
    fun aRecoverableServerErrorSucceedsOnRetry() = runTest {
        var seen = 0
        val transport = FakeTransport {
            seen++
            if (seen == 1) respondError(HttpStatusCode.ServiceUnavailable) else json(Fixtures.ravShiurimCount)
        }
        val count = testClient(transport, KolHalashonOptions(retries = 2)).use { it.ravShiurimCount(674) }
        assertEquals(5852, count)
        assertEquals(2, transport.calls.size)
    }

    @Test
    fun malformedJsonBecomesAParseError() = runTest {
        val failure = failureOf(FakeTransport { json("this is not json") })
        val parse = assertIs<KolHalashonParseError>(failure)
        assertTrue(parse.rawExcerpt.contains("not json"))
    }

    @Test
    fun anObjectWhereAnArrayWasExpectedIsAParseError() = runTest {
        val failure = failureOf(FakeTransport { json("""{"FileId":1}""") })
        assertIs<KolHalashonParseError>(failure)
    }

    @Test
    fun aTransportFailureIsWrappedWithoutAStatus() = runTest {
        val transport = FakeTransport { error("connection reset") }
        val failure = failureOf(transport)
        val http = assertIs<KolHalashonHttpError>(failure)
        assertNull(http.status)
        assertTrue(http.message!!.contains("rav=674"))
    }

    @Test
    fun everyErrorSharesOneBaseType() = runTest {
        val failures = listOf(
            failureOf(FakeTransport { cloudflareChallenge() }),
            failureOf(FakeTransport { respondError(HttpStatusCode.NotFound) }),
            failureOf(FakeTransport { json("nonsense") }),
            failureOf(FakeTransport { respondError(HttpStatusCode.BadRequest) }),
        )
        failures.forEach { assertIs<KolHalashonError>(it) }
    }
}
