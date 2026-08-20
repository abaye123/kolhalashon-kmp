package dev.kdroid.kolhalashon

/**
 * How a [KolHalashonClient] talks to the API.
 *
 * @property baseUrl the JSON API root. Point this at a proxy to work around the API's CORS policy
 *   from a browser.
 * @property siteBaseUrl where static assets (rav portraits, video stills) are served from. Used to
 *   fill [Shiur.imageUrl].
 * @property userAgent sent on every request. A desktop browser string is required: the API answers
 *   `403` to requests that do not look like a browser.
 * @property origin sent as the `Origin` header. The API only accepts the site's own origin.
 * @property language the default language filter for calls that take one.
 * @property timeoutMillis per-request timeout, applied only to clients this library creates. An
 *   injected [io.ktor.client.HttpClient] keeps whatever timeouts it was built with.
 * @property retries how many extra attempts an idempotent `GET` gets after a transport failure or a
 *   `5xx`, with exponential backoff. Cloudflare challenges are never retried.
 * @property maxConcurrency the ceiling on in-flight requests when
 *   [KolHalashonClient.allRavShiurim] is asked to fetch pages concurrently. Kept low on purpose.
 * @property minRequestIntervalMillis a floor on the gap between two requests from this client.
 *   Off by default so a single call is not artificially slowed. Set it to 1000 or more before
 *   walking a whole rav: bursts are what trip the API's bot protection, and once tripped every
 *   request from the address is challenged for a long while.
 */
public data class KolHalashonOptions(
    public val baseUrl: String = KolHalashonUrls.API_BASE_URL,
    public val siteBaseUrl: String = KolHalashonUrls.SITE_BASE_URL,
    public val userAgent: String = DEFAULT_USER_AGENT,
    public val origin: String = DEFAULT_ORIGIN,
    public val language: ShiurLanguage = ShiurLanguage.ANY,
    public val timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS,
    public val retries: Int = DEFAULT_RETRIES,
    public val maxConcurrency: Int = DEFAULT_MAX_CONCURRENCY,
    public val minRequestIntervalMillis: Long = 0,
) {
    init {
        require(retries >= 0) { "retries must not be negative, was $retries" }
        require(maxConcurrency > 0) { "maxConcurrency must be positive, was $maxConcurrency" }
        require(timeoutMillis > 0) { "timeoutMillis must be positive, was $timeoutMillis" }
        require(minRequestIntervalMillis >= 0) {
            "minRequestIntervalMillis must not be negative, was $minRequestIntervalMillis"
        }
    }

    public companion object {
        public const val DEFAULT_USER_AGENT: String =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        public const val DEFAULT_ORIGIN: String = "https://www.kolhalashon.com"
        public const val DEFAULT_TIMEOUT_MILLIS: Long = 30_000
        public const val DEFAULT_RETRIES: Int = 2
        public const val DEFAULT_MAX_CONCURRENCY: Int = 4
    }
}
