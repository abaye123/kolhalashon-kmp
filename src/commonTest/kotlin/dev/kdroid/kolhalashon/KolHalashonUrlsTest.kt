package dev.kdroid.kolhalashon

import kotlin.test.Test
import kotlin.test.assertEquals

class KolHalashonUrlsTest {
    @Test
    fun audioUrlsForKnownFileIds() {
        assertEquals(
            "https://srv.kolhalashon.com/api/files/GetMp3FileToPlay/42740657",
            KolHalashonUrls.audio(42_740_657),
        )
        assertEquals(
            "https://srv.kolhalashon.com/api/files/GetMp3FileToPlay/42715003",
            KolHalashonUrls.audio(42_715_003),
        )
    }

    @Test
    fun thumbnailUrlsForKnownFileIds() {
        // Both pinned against the live site: these two paths return real JPEG data.
        assertEquals(
            "https://www.kolhalashon.com/imgs/VideoThumbNails/42740/42740657.jpg",
            KolHalashonUrls.thumbnail(42_740_657),
        )
        assertEquals(
            "https://www.kolhalashon.com/imgs/VideoThumbNails/42715/42715003.webp",
            KolHalashonUrls.thumbnail(42_715_003, webp = true),
        )
    }

    @Test
    fun padsShortFileIdsToEightDigits() {
        assertEquals("00001234", KolHalashonUrls.shiurFileName(1234))
        assertEquals("00001", KolHalashonUrls.shiurFolderName(1234))
        assertEquals("01234567", KolHalashonUrls.shiurFileName(1_234_567))
        assertEquals("01234", KolHalashonUrls.shiurFolderName(1_234_567))
    }

    @Test
    fun ravPortraitsFromFileNameAndFromId() {
        assertEquals("https://www.kolhalashon.com/imgs/Ravs/0674.jpg", KolHalashonUrls.ravImage("0674.jpg"))
        assertEquals("https://www.kolhalashon.com/imgs/Ravs/0674.jpg", KolHalashonUrls.ravImage(674))
        // Past 9999 the site pads to six rather than four.
        assertEquals("https://www.kolhalashon.com/imgs/Ravs/012345.jpg", KolHalashonUrls.ravImage(12_345))
    }

    @Test
    fun websitePages() {
        assertEquals(
            "https://www.kolhalashon.com/he/regularSite/playShiur/42740657/-1/0/false",
            KolHalashonUrls.shiurPage(42_740_657),
        )
        assertEquals(
            "https://www.kolhalashon.com/en/regularSite/playShiur/42740657/-1/0/false",
            KolHalashonUrls.shiurPage(42_740_657, lang = "en"),
        )
        assertEquals("https://www.kolhalashon.com/he/regularSite/ravs/674", KolHalashonUrls.ravPage(674))
    }

    @Test
    fun toleratesABaseUrlWithoutATrailingSlash() {
        assertEquals(
            "https://example.test/api/files/GetMp3FileToPlay/7",
            KolHalashonUrls.audio(7, apiBaseUrl = "https://example.test/api"),
        )
    }
}
