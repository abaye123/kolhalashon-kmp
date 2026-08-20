package dev.kdroid.kolhalashon

import dev.kdroid.kolhalashon.internal.generateSiteKey
import dev.kdroid.kolhalashon.internal.isCloudflareChallenge
import dev.kdroid.kolhalashon.internal.parseRecordDate
import dev.kdroid.kolhalashon.internal.parseShiurDuration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ParsingHelpersTest {
    @Test
    fun parsesDotNetTimeSpans() {
        assertEquals(1.hours + 30.minutes + 54.seconds, parseShiurDuration("01:30:54"))
        assertEquals(58.minutes + 7.seconds, parseShiurDuration("58:07"))
        assertEquals(2.hours + 5.seconds, parseShiurDuration("2:00:05"))
        // .NET serializes sub-second precision; it must not derail the parse.
        assertEquals(1.hours + 500.milliseconds, parseShiurDuration("01:00:00.5000000"))
    }

    @Test
    fun unparseableDurationsAreNullNotZero() {
        assertNull(parseShiurDuration(null))
        assertNull(parseShiurDuration(""))
        assertNull(parseShiurDuration("לא זמין"))
        assertNull(parseShiurDuration("90 minutes"))
        assertNull(parseShiurDuration("1:2:3:4"))
        assertNull(parseShiurDuration("-1:00:00"))
    }

    @Test
    fun parsesRecordDatesAsLocalWallClockTime() {
        val parsed = parseRecordDate("2026-08-18T21:37:19")
        assertEquals(2026, parsed?.year)
        assertEquals(18, parsed?.day)
        assertEquals(37, parsed?.minute)
        assertNull(parseRecordDate("not a date"))
        assertNull(parseRecordDate(null))
    }

    @Test
    fun siteKeyMatchesTheShapeTheSiteGenerates() {
        repeat(50) {
            val key = generateSiteKey()
            assertTrue(key.startsWith("Bearer "))
            val value = key.removePrefix("Bearer ")
            assertEquals(7, value.length)
            assertTrue(value.all { c -> c in '0'..'9' || c in 'a'..'z' }, "unexpected character in $value")
        }
    }

    @Test
    fun recognisesACloudflareChallenge() {
        assertTrue(
            isCloudflareChallenge(403, "text/html; charset=UTF-8", "challenge", Fixtures.cloudflareChallenge),
        )
        // Some proxies strip the marker header, so the body has to be enough on its own.
        assertTrue(isCloudflareChallenge(403, "text/html; charset=UTF-8", null, Fixtures.cloudflareChallenge))
        assertTrue(isCloudflareChallenge(503, null, null, "<html><head><title>Just a moment...</title>"))
    }

    @Test
    fun doesNotMistakeARealApiRefusalForAChallenge() {
        assertFalse(isCloudflareChallenge(403, "application/json", null, """{"error":"forbidden"}"""))
        assertFalse(isCloudflareChallenge(404, "text/html", null, "<html><body>Not found</body></html>"))
        assertFalse(isCloudflareChallenge(200, "application/json", null, "[]"))
    }
}
