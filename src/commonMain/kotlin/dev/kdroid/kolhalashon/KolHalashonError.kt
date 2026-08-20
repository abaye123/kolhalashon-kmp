package dev.kdroid.kolhalashon

/**
 * Base of every failure this library raises. Nothing else escapes a client call: transport
 * exceptions and serialization exceptions are both wrapped before they reach you.
 *
 * Messages always name the operation and the id involved, so a log line is enough to reproduce.
 */
public sealed class KolHalashonError(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * The server answered, but not with something usable.
 *
 * @property status the HTTP status, or `null` when the request never got a response at all
 *   (DNS failure, connection reset, timeout). The [cause] carries the transport exception in that case.
 * @property bodyExcerpt the first [BODY_EXCERPT_LIMIT] characters of the response body, which is
 *   usually where the server puts its reason.
 */
public class KolHalashonHttpError(
    public val operation: String,
    public val url: String,
    public val status: Int?,
    public val bodyExcerpt: String,
    cause: Throwable? = null,
) : KolHalashonError(
    buildString {
        append(operation)
        append(" failed")
        if (status != null) append(" with HTTP $status")
        append(" for ")
        append(url)
        if (bodyExcerpt.isNotBlank()) {
            append(": ")
            append(bodyExcerpt)
        }
    },
    cause,
) {
    public companion object {
        /** How much of a response body is kept in an error message. */
        public const val BODY_EXCERPT_LIMIT: Int = 200
    }
}

/**
 * Cloudflare turned the request away before it reached the API.
 *
 * This is not an authentication failure and no credential will fix it: the API sits behind Cloudflare
 * bot protection, and a burst of requests from one address trips an interstitial challenge that is
 * served as `HTTP 403` with an HTML body reading "Just a moment...". The only remedy is to stop
 * calling for a while.
 *
 * The library never retries this automatically, because retrying is exactly what prolongs the block.
 *
 * @property retryAfterSeconds the server's `Retry-After` if it sent one; usually it does not.
 */
public class KolHalashonRateLimitedError(
    public val operation: String,
    public val url: String,
    public val status: Int,
    public val retryAfterSeconds: Long? = null,
) : KolHalashonError(
    "$operation was blocked by Cloudflare bot protection (HTTP $status) for $url. " +
        "This is rate limiting, not an auth failure: back off" +
        (retryAfterSeconds?.let { " for at least $it seconds" } ?: " and retry later") +
        ", and do not retry in a tight loop.",
)

/**
 * A response arrived and was not understood.
 *
 * @property rawExcerpt the first [KolHalashonHttpError.BODY_EXCERPT_LIMIT] characters of what could
 *   not be parsed, so the failure is diagnosable from a log alone.
 */
public class KolHalashonParseError(public val what: String, public val rawExcerpt: String, cause: Throwable? = null) :
    KolHalashonError("Could not parse $what: $rawExcerpt", cause)

/** Nothing exists at the requested id, either because of a 404 or because the body came back empty. */
public class KolHalashonNotFoundError(public val what: String) : KolHalashonError("$what was not found")

/** The shiur is marked `IsLocked` and needs a Kol Halashon subscription this library cannot supply. */
public class KolHalashonLockedError(public val fileId: Long) : KolHalashonError("Shiur $fileId is locked and requires a subscription")
