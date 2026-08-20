package dev.kdroid.kolhalashon

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ShiurParsingTest {
    private suspend fun page(): ShiurPage {
        val transport = FakeTransport { json(Fixtures.ravShiurim) }
        return testClient(transport).use { it.ravShiurim(ShiurQuery(ravId = 674, rowsPerPage = 3)) }
    }

    @Test
    fun parsesTheCapturedResponse() = runTest {
        val first = page().items.first()
        assertEquals(42_740_657L, first.fileId)
        assertEquals(674, first.ravId)
        assertEquals("הרב אלימלך בידרמן", first.ravNameHebrew)
        assertEquals("Harav Elimelech Biderman", first.ravNameEnglish)
        assertEquals(3, first.languageId)
        assertEquals(ShiurLanguage.YIDDISH, first.language)
        assertEquals(123_977, first.folderId)
        assertEquals(125, first.downloadCount)
        assertFalse(first.isLocked)
        assertFalse(first.isWomenOnly)
    }

    @Test
    fun keepsBothTitlesRatherThanPickingOne() = runTest {
        val first = page().items.first()
        assertTrue(first.titleHebrew!!.startsWith("פרשת כי תצא"))
        assertTrue(first.titleEnglish!!.endsWith("Parashat Ki Tetze, Elul"))
    }

    @Test
    fun derivesDurationAndDate() = runTest {
        val items = page().items
        assertEquals("01:30:54", items[0].durationText)
        assertEquals(90.minutes + 54.seconds, items[0].duration)
        assertEquals(2026, items[0].recordDate?.year)
        assertEquals(21, items[0].recordDate?.hour)
        // A two-part duration has no hours component.
        assertEquals(58.minutes + 7.seconds, items[1].duration)
    }

    @Test
    fun dropsEmptyCategories() = runTest {
        val items = page().items
        assertEquals(2, items[0].categories.size)
        assertEquals(listOf("000604", "014887"), items[0].categoryIds)
        // The second item has no CatDesc2 at all.
        assertEquals(listOf("שיעורים ושיחות בחסידות"), items[1].categories)
    }

    @Test
    fun buildsMediaAndImageUrls() = runTest {
        val items = page().items
        assertEquals("https://srv.kolhalashon.com/api/files/GetMp3FileToPlay/42740657", items[0].audioUrl)
        // ImageType 1 with video: the site shows the video still.
        assertEquals(
            "https://www.kolhalashon.com/imgs/VideoThumbNails/42740/42740657.jpg",
            items[0].imageUrl,
        )
        // ImageType 3: the site shows the rav portrait.
        assertEquals("https://www.kolhalashon.com/imgs/Ravs/0674.jpg", items[1].imageUrl)
    }

    @Test
    fun readsAvailableQualities() = runTest {
        val items = page().items
        assertEquals(
            setOf(MediaQuality.AUDIO, MediaQuality.VIDEO, MediaQuality.HD_VIDEO),
            items[0].availableQualities,
        )
        assertEquals(setOf(MediaQuality.AUDIO), items[1].availableQualities)
        assertTrue(items[1].hasAudio)
    }

    @Test
    fun skipsAMalformedRowWithoutLosingThePage() = runTest {
        val result = page()
        // The fixture's third row has no FileId.
        assertEquals(2, result.items.size)
        assertEquals(1, result.skippedMalformed)
        // Two good rows plus one skipped still fills the requested page, so there may be more.
        assertTrue(result.hasMore)
    }

    @Test
    fun refusesToHandOutAudioForLockedContent() = runTest {
        val items = page().items
        assertEquals(items[0].audioUrl, items[0].playableAudioUrl())
        val failure = runCatching { items[1].playableAudioUrl() }.exceptionOrNull()
        assertTrue(failure is KolHalashonLockedError)
        assertTrue(failure.message!!.contains("42715003"))
    }

    @Test
    fun parsesFolders() = runTest {
        val transport = FakeTransport { json(Fixtures.ravFolders) }
        val folders = testClient(transport).use { it.ravFolders(674) }
        assertEquals(2, folders.size)
        assertEquals(123_977, folders[0].folderId)
        assertEquals("014887", folders[0].catId)
        assertEquals(812, folders[0].leafCount)
        assertEquals(ShiurLanguage.HEBREW, folders[0].language)
        assertEquals("0", folders[0].accessCode)
        assertFalse(folders[0].hiddenFromWeb)
        assertTrue(folders[1].hiddenFromPhone)
        // A JSON null must not become the string "null".
        assertNull(folders[1].accessCode)
        assertNotNull(folders[1].name)
    }

    @Test
    fun readsTheCountEnvelope() = runTest {
        val transport = FakeTransport { json(Fixtures.ravShiurimCount) }
        val count = testClient(transport).use { it.ravShiurimCount(674) }
        assertEquals(5852, count)
        assertEquals(
            "https://srv.kolhalashon.com/api/Ravs/WebSite_GetRavShiurimCount/674/-1",
            transport.calls.single().request.url.toString(),
        )
    }
}
