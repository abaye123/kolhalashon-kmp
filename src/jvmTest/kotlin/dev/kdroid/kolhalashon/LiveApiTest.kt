package dev.kdroid.kolhalashon

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Documents what the real API actually does. Skipped unless `KOLHALASHON_LIVE=1` is set, and CI must
 * never depend on it: the API is behind Cloudflare bot protection that answers `403` to anything it
 * decides is automated, so these can fail for reasons that have nothing to do with this library.
 *
 * Requests are spaced deliberately. Do not remove the interval and do not add more calls here.
 */
class LiveApiTest {
    private val enabled = System.getenv("KOLHALASHON_LIVE") == "1"

    private fun liveClient() = KolHalashonClient(
        KolHalashonOptions(retries = 0, minRequestIntervalMillis = 20_000),
    )

    @Test
    fun ravBidermanHasThousandsOfShiurim() = runTest {
        if (!enabled) return@runTest
        liveClient().use { client ->
            val count = client.ravShiurimCount(BIDERMAN)
            assertTrue(count > 1000, "expected rav $BIDERMAN to have thousands of shiurim, got $count")
        }
    }

    @Test
    fun newestFirstReturnsPlayableShiurim() = runTest {
        if (!enabled) return@runTest
        liveClient().use { client ->
            val page = client.ravShiurim(ShiurQuery(ravId = BIDERMAN, rowsPerPage = 3))
            assertEquals(0, page.skippedMalformed, "the wire format has drifted")
            assertTrue(page.items.isNotEmpty())
            val newest = page.items.first()
            assertEquals(BIDERMAN, newest.ravId)
            assertTrue(newest.audioUrl.endsWith("/${newest.fileId}"))
            // SearchOrder 7 is treated as newest-first; this is the assertion that checks it.
            val dates = page.items.mapNotNull { it.recordDate }
            assertEquals(dates.sortedDescending(), dates, "SearchOrder 7 is no longer newest-first")
        }
    }

    private companion object {
        /** הרב אלימלך בידרמן. */
        const val BIDERMAN = 674
    }
}
