package dev.kdroid.kolhalashon.internal

import kotlin.random.Random

private const val SITE_KEY_LENGTH = 7
private const val BASE36 = "0123456789abcdefghijklmnopqrstuvwxyz"

/**
 * Builds the `authorization-site-key` header value.
 *
 * This is NOT a secret and NOT a credential. The website generates it client-side with
 * `Math.random().toString(36).slice(2,9)` on every page load, and the server does not validate it:
 * any seven base36 characters are accepted. It is reproduced here only because the request is
 * rejected when the header is missing altogether. There is nothing to leak and nothing to rotate.
 */
internal fun generateSiteKey(random: Random = Random.Default): String = "Bearer " + buildString(SITE_KEY_LENGTH) {
    repeat(SITE_KEY_LENGTH) { append(BASE36[random.nextInt(BASE36.length)]) }
}
