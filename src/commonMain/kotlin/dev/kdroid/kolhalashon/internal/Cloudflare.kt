package dev.kdroid.kolhalashon.internal

/**
 * Cloudflare's own marker header. When it is present the request never reached the origin, whatever
 * the status code says.
 */
internal const val CF_MITIGATED_HEADER = "cf-mitigated"

private val CHALLENGE_MARKERS = listOf(
    "just a moment",
    "cf-browser-verification",
    "challenges.cloudflare.com",
    "cf_chl_opt",
    "attention required",
    "enable javascript and cookies to continue",
)

private val CHALLENGE_STATUSES = setOf(403, 429, 503)

/**
 * Whether a response is a Cloudflare bot-protection interstitial rather than an answer from the API.
 *
 * The distinction matters because the challenge is served as `403`, which reads like an
 * authorization failure and invites callers to go hunting for a credential that does not exist. The
 * real cause is request volume from one address, and the real fix is to stop calling for a while.
 *
 * A JSON body is never a challenge, so a genuine `403` from the API is still reported as one.
 */
internal fun isCloudflareChallenge(status: Int, contentType: String?, cfMitigated: String?, body: String): Boolean {
    if (cfMitigated != null) return true
    if (status !in CHALLENGE_STATUSES) return false
    val looksLikeHtml = contentType?.contains("html", ignoreCase = true) == true ||
        body.trimStart().startsWith("<", ignoreCase = true)
    if (!looksLikeHtml) return false
    val haystack = body.take(CHALLENGE_SCAN_LIMIT).lowercase()
    return CHALLENGE_MARKERS.any { it in haystack }
}

/** Challenge markers all sit in the document head, so there is no reason to scan a whole page. */
private const val CHALLENGE_SCAN_LIMIT = 4096
