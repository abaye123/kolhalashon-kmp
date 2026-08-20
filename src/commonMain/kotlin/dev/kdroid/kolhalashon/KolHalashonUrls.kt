package dev.kdroid.kolhalashon

/**
 * Pure URL builders for Kol Halashon media and pages.
 *
 * Nothing here performs I/O or needs a [KolHalashonClient]. That is deliberate: a media player is
 * handed [audio] directly, and an image loader is handed [ravImage] or [thumbnail], neither of which
 * should have to construct an HTTP client first.
 */
public object KolHalashonUrls {
    /** Base of the JSON API. Every client call is relative to this. */
    public const val API_BASE_URL: String = "https://srv.kolhalashon.com/api/"

    /**
     * The API host the website itself talks to. It serves the same endpoints as [API_BASE_URL] and
     * is worth trying as a fallback, since the two sit behind separate Cloudflare configurations.
     */
    public const val SITE_API_BASE_URL: String = "https://www.kolhalashon.com/api/"

    /** Base of the public website, which is also where the static images and PDFs live. */
    public const val SITE_BASE_URL: String = "https://www.kolhalashon.com/"

    /**
     * The site pads a file id to this many digits before using it in a static asset path. Taken
     * verbatim from the site bundle (`fileNameLengthFormat=8`).
     */
    private const val FILE_NAME_LENGTH = 8

    /** The site groups thumbnails into folders named after the first five digits of the padded id. */
    private const val FOLDER_NAME_LENGTH = 5

    private const val SHORT_RAV_ID_MAX = 9999
    private const val SHORT_RAV_ID_LENGTH = 4
    private const val LONG_RAV_ID_LENGTH = 6

    /**
     * Streamable audio for a shiur.
     *
     * The response is a ranged `audio/mp3` stream, so it is safe to hand straight to a player. Note
     * that the server answers with `access-control-allow-origin: https://www.kolhalashon.com`, so a
     * browser page that is not the site itself cannot fetch it without a proxy.
     */
    public fun audio(fileId: Long, apiBaseUrl: String = API_BASE_URL): String =
        "${apiBaseUrl.ensureTrailingSlash()}files/GetMp3FileToPlay/$fileId"

    /**
     * Portrait of a rav, from the `RavImageFileName` carried on a [Shiur] (for example `0674.jpg`).
     */
    public fun ravImage(imageFileName: String, siteBaseUrl: String = SITE_BASE_URL): String =
        "${siteBaseUrl.ensureTrailingSlash()}imgs/Ravs/$imageFileName"

    /**
     * Portrait of a rav when all you have is the rav id.
     *
     * The site pads the id to four digits, or to six once it passes 9999. Rav 674 becomes `0674.jpg`.
     */
    public fun ravImage(ravId: Int, siteBaseUrl: String = SITE_BASE_URL): String {
        val padded = if (ravId > SHORT_RAV_ID_MAX) {
            ravId.toString().padStart(LONG_RAV_ID_LENGTH, '0')
        } else {
            ravId.toString().padStart(SHORT_RAV_ID_LENGTH, '0')
        }
        return ravImage("$padded.jpg", siteBaseUrl)
    }

    /**
     * Video still for a shiur. Only meaningful when the shiur has video; audio-only shiurim show the
     * rav portrait instead, which is what [Shiur.imageUrl] already picks for you.
     *
     * @param webp request the smaller `.webp` variant that the site uses for hover previews.
     */
    public fun thumbnail(fileId: Long, siteBaseUrl: String = SITE_BASE_URL, webp: Boolean = false): String {
        val extension = if (webp) "webp" else "jpg"
        return "${siteBaseUrl.ensureTrailingSlash()}imgs/VideoThumbNails/" +
            "${shiurFolderName(fileId)}/${shiurFileName(fileId)}.$extension"
    }

    /**
     * The human-facing website page for a shiur, suitable for an "open in browser" action.
     *
     * The trailing `-1/0/false` are the route's playlist, start-second and autoplay segments; the
     * site always emits them, and the route does not match without them.
     */
    public fun shiurPage(fileId: Long, lang: String = "he", siteBaseUrl: String = SITE_BASE_URL): String =
        "${siteBaseUrl.ensureTrailingSlash()}$lang/regularSite/playShiur/$fileId/-1/0/false"

    /** The human-facing website page for a rav. */
    public fun ravPage(ravId: Int, lang: String = "he", siteBaseUrl: String = SITE_BASE_URL): String =
        "${siteBaseUrl.ensureTrailingSlash()}$lang/regularSite/ravs/$ravId"

    /** `42740657` becomes `42740657`; `1234` becomes `00001234`. */
    internal fun shiurFileName(fileId: Long): String = fileId.toString().padStart(FILE_NAME_LENGTH, '0')

    /** `42740657` becomes `42740`; `1234` becomes `00001`. */
    internal fun shiurFolderName(fileId: Long): String = shiurFileName(fileId).take(FOLDER_NAME_LENGTH)

    private fun String.ensureTrailingSlash(): String = if (endsWith("/")) this else "$this/"
}
