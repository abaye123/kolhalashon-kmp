package dev.kdroid.kolhalashon

import dev.kdroid.kolhalashon.internal.CF_MITIGATED_HEADER
import dev.kdroid.kolhalashon.internal.RavFolderWire
import dev.kdroid.kolhalashon.internal.ScalarWire
import dev.kdroid.kolhalashon.internal.SearchRequest
import dev.kdroid.kolhalashon.internal.ShiurWire
import dev.kdroid.kolhalashon.internal.generateSiteKey
import dev.kdroid.kolhalashon.internal.isCloudflareChallenge
import dev.kdroid.kolhalashon.internal.toRavFolder
import dev.kdroid.kolhalashon.internal.toShiur
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * A client for the public Kol Halashon content API.
 *
 * One instance owns one HTTP connection pool and is safe to share across coroutines. Build it once
 * and keep it; building one per request throws away keep-alive and is the single easiest way to
 * trip the API's bot protection.
 *
 * ```kotlin
 * KolHalashonClient().use { client ->
 *     val newest = client.ravShiurim(ShiurQuery(ravId = 674)).items.first()
 *     player.play(newest.audioUrl)
 * }
 * ```
 *
 * @param options transport and default-filter settings.
 * @param httpClient an engine to borrow instead of creating one. Pass your app's shared client to
 *   reuse its connection pool, or a `MockEngine`-backed one in tests. A borrowed client is never
 *   configured and never closed by [close]; it is used exactly as handed over.
 */
public class KolHalashonClient(public val options: KolHalashonOptions = KolHalashonOptions(), httpClient: HttpClient? = null) :
    AutoCloseable {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        // The search endpoint wants every one of its eighteen filter slots present, sentinels
        // included, so defaults must be written out rather than elided.
        encodeDefaults = true
    }

    private val ownsHttpClient = httpClient == null
    private val http = httpClient ?: createHttpClient()

    private val throttleGate = Mutex()
    private var lastRequestMark: TimeMark? = null

    // ---------------------------------------------------------------- lectures of one rav

    /**
     * One page of a rav's shiurim.
     *
     * Rows the server sends that this library cannot understand are dropped rather than thrown; see
     * [ShiurPage.skippedMalformed].
     *
     * @throws KolHalashonRateLimitedError when Cloudflare turned the request away.
     * @throws KolHalashonHttpError on any other unusable response.
     * @throws KolHalashonParseError when the response was not a JSON array at all.
     */
    public suspend fun ravShiurim(query: ShiurQuery): ShiurPage = shiurSearch(
        operation = "ravShiurim(rav=${query.ravId}, fromRow=${query.fromRow})",
        path = RAV_SHIURIM_PATH,
        request = SearchRequest.from(query),
        fromRow = query.fromRow,
        rowsPerPage = query.rowsPerPage,
    )

    /**
     * How many shiurim a rav has, which is the only place the API reports a total at all.
     *
     * @param language `ANY` counts every language.
     */
    public suspend fun ravShiurimCount(ravId: Int, language: ShiurLanguage = options.language): Int {
        val operation = "ravShiurimCount(rav=$ravId)"
        val raw = requestText(operation, "Ravs/WebSite_GetRavShiurimCount/$ravId/${language.id}", null)
        val scalar = decodeObject(operation, raw, ScalarWire.serializer())
        return scalar.varInt
            ?: throw KolHalashonParseError("$operation response", raw.take(KolHalashonHttpError.BODY_EXCERPT_LIMIT))
    }

    /**
     * Every shiur of a rav, page by page, as a cold [Flow].
     *
     * Nothing is fetched until collection starts, no page is fetched until the previous one has been
     * consumed, and cancelling the collector stops the walk. The full 5852-item list of rav 674 is
     * never held in memory.
     *
     * @param concurrency how many pages may be in flight at once, clamped to
     *   [KolHalashonOptions.maxConcurrency]. The default of 1 walks strictly in order. Anything
     *   higher first asks for [ravShiurimCount] so it knows where the list ends, and **does not
     *   preserve order** across pages.
     */
    public fun allRavShiurim(query: ShiurQuery, concurrency: Int = 1): Flow<Shiur> {
        require(concurrency > 0) { "concurrency must be positive, was $concurrency" }
        val effective = concurrency.coerceAtMost(options.maxConcurrency)
        return if (effective == 1) sequentialShiurim(query) else concurrentShiurim(query, effective)
    }

    // ---------------------------------------------------------------- browsing a rav

    /** A rav's top-level folders, in the order the site would show them as tabs. */
    public suspend fun ravFolders(ravId: Int, language: ShiurLanguage = options.language): List<RavFolder> {
        val operation = "ravFolders(rav=$ravId)"
        val raw = requestText(operation, "Ravs/GetRavMainFolders/$ravId/${language.id}", null)
        return decodeArray(operation, raw, RavFolderWire.serializer()) { it.toRavFolder() }.items
    }

    /**
     * One page of the shiurim inside a folder, the ids for which come from [ravFolders].
     *
     * This is the same search endpoint as [ravShiurim] wearing a different hat, so everything said
     * there holds here: unreadable rows are dropped rather than thrown, and a short page is the only
     * end-of-list signal there is.
     *
     * @param language a filter on the content language, sent as the body's `LangID`. As on
     *   [ShiurQuery.language] this is best-effort; with the default the body is the known-good one.
     * @throws KolHalashonRateLimitedError when Cloudflare turned the request away.
     * @throws KolHalashonHttpError on any other unusable response.
     * @throws KolHalashonParseError when the response was not a JSON array at all.
     */
    public suspend fun shiurimUnderFolder(
        folderId: Int,
        fromRow: Int = 0,
        rowsPerPage: Int = ShiurQuery.DEFAULT_ROWS_PER_PAGE,
        order: SearchOrder = SearchOrder.NEWEST_FIRST,
        language: ShiurLanguage = options.language,
    ): ShiurPage {
        require(fromRow >= 0) { "fromRow must not be negative, was $fromRow" }
        require(rowsPerPage > 0) { "rowsPerPage must be positive, was $rowsPerPage" }
        return shiurSearch(
            operation = "shiurimUnderFolder(folder=$folderId, fromRow=$fromRow)",
            path = FOLDER_SHIURIM_PATH,
            request = SearchRequest.of(
                generalId = folderId,
                fromRow = fromRow,
                rows = rowsPerPage,
                order = order,
                language = language,
            ),
            fromRow = fromRow,
            rowsPerPage = rowsPerPage,
        )
    }

    /**
     * Every shiur inside a folder, page by page, as a cold [Flow], with the same laziness and
     * cancellation behaviour as [allRavShiurim].
     *
     * There is deliberately no concurrency knob here. Fetching pages in parallel needs a total to
     * bound the walk with, and the API reports a count for a rav only - nothing answers "how many
     * shiurim are under this folder", so a parallel walk would have nowhere to stop.
     */
    public fun allShiurimUnderFolder(
        folderId: Int,
        fromRow: Int = 0,
        rowsPerPage: Int = ShiurQuery.DEFAULT_ROWS_PER_PAGE,
        order: SearchOrder = SearchOrder.NEWEST_FIRST,
        language: ShiurLanguage = options.language,
    ): Flow<Shiur> = flow {
        var offset = fromRow
        while (currentCoroutineContext().isActive) {
            val page = shiurimUnderFolder(folderId, offset, rowsPerPage, order, language)
            page.items.forEach { emit(it) }
            if (!page.hasMore) break
            offset = page.nextFromRow
        }
    }

    // ---------------------------------------------------------------- teardown

    /** Closes the connection pool, unless the [HttpClient] was borrowed rather than created here. */
    override fun close() {
        if (ownsHttpClient) http.close()
    }

    // ---------------------------------------------------------------- internals

    /**
     * The shared half of every shiur search: one POST, one array of rows, one [ShiurPage]. The
     * endpoints differ only in the path and in what `GeneralID` on the body means.
     */
    private suspend fun shiurSearch(operation: String, path: String, request: SearchRequest, fromRow: Int, rowsPerPage: Int): ShiurPage {
        val body = json.encodeToString(SearchRequest.serializer(), request)
        val raw = requestText(operation, path, body)
        val decoded = decodeArray(operation, raw, ShiurWire.serializer()) {
            it.toShiur(options.siteBaseUrl, options.baseUrl)
        }
        return ShiurPage(
            items = decoded.items,
            fromRow = fromRow,
            rowsPerPage = rowsPerPage,
            skippedMalformed = decoded.skipped,
        )
    }

    private fun sequentialShiurim(query: ShiurQuery): Flow<Shiur> = flow {
        var fromRow = query.fromRow
        while (currentCoroutineContext().isActive) {
            val page = ravShiurim(query.copy(fromRow = fromRow))
            page.items.forEach { emit(it) }
            if (!page.hasMore) break
            fromRow = page.nextFromRow
        }
    }

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    private fun concurrentShiurim(query: ShiurQuery, concurrency: Int): Flow<Shiur> = flow {
        val total = ravShiurimCount(query.ravId, query.language)
        val remaining = (total - query.fromRow).coerceAtLeast(0)
        val pageCount = (remaining + query.rowsPerPage - 1) / query.rowsPerPage
        emitAll(
            (0 until pageCount).asFlow()
                .map { index -> query.copy(fromRow = query.fromRow + index * query.rowsPerPage) }
                .flatMapMerge(concurrency) { pageQuery ->
                    flow { ravShiurim(pageQuery).items.forEach { emit(it) } }
                },
        )
    }

    /** Keeps requests from this client at least [KolHalashonOptions.minRequestIntervalMillis] apart. */
    private suspend fun throttle() {
        val interval = options.minRequestIntervalMillis
        if (interval <= 0) return
        throttleGate.withLock {
            val since = lastRequestMark?.elapsedNow()?.inWholeMilliseconds
            if (since != null && since < interval) delay(interval - since)
            lastRequestMark = TimeSource.Monotonic.markNow()
        }
    }

    private fun createHttpClient(): HttpClient = HttpClient {
        // Errors are mapped by hand below, so a non-2xx must come back as a response, not an exception.
        expectSuccess = false
        install(ContentNegotiation) { json(json) }
        install(HttpTimeout) {
            requestTimeoutMillis = options.timeoutMillis
            connectTimeoutMillis = options.timeoutMillis
            socketTimeoutMillis = options.timeoutMillis
        }
    }

    private fun HttpRequestBuilder.applySiteHeaders() {
        header(HttpHeaders.Accept, "application/json, text/plain, */*")
        header(SITE_KEY_HEADER, generateSiteKey())
        header(HttpHeaders.Origin, options.origin)
        header(HttpHeaders.Referrer, "${options.origin}/")
        header(HttpHeaders.UserAgent, options.userAgent)
    }

    /**
     * Runs one API call and hands back the raw body.
     *
     * Retries apply to `GET` only, and only to transport failures and `5xx`. A Cloudflare challenge
     * is never retried: retrying is what keeps the block alive.
     */
    @Suppress("ThrowsCount")
    private suspend fun requestText(operation: String, path: String, jsonBody: String?): String {
        val url = options.baseUrl.trimEnd('/') + "/" + path.trimStart('/')
        val retryable = jsonBody == null
        var attempt = 0
        var lastFailure: Throwable? = null
        while (true) {
            if (attempt > 0) delay(BACKOFF_BASE_MILLIS shl (attempt - 1))
            throttle()
            val response = try {
                http.request(url) {
                    method = if (jsonBody == null) HttpMethod.Get else HttpMethod.Post
                    applySiteHeaders()
                    if (jsonBody != null) {
                        contentType(ContentType.Application.Json)
                        setBody(jsonBody)
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (@Suppress("TooGenericExceptionCaught") failure: Throwable) {
                lastFailure = failure
                null
            }

            val exhausted = !retryable || attempt >= options.retries
            if (response == null) {
                if (exhausted) {
                    throw KolHalashonHttpError(operation, url, null, "no response from server", lastFailure)
                }
            } else {
                // The body channel can only be drained once, so read it here and pass it around.
                val text = response.bodyAsText()
                val status = response.status.value
                if (isChallenge(response, text)) throw rateLimited(operation, url, response, status)
                if (status == HTTP_NOT_FOUND) throw KolHalashonNotFoundError("$operation at $url")
                if (status in HTTP_OK until HTTP_MULTIPLE_CHOICES) return text
                if (status < HTTP_SERVER_ERROR || exhausted) {
                    throw KolHalashonHttpError(
                        operation,
                        url,
                        status,
                        text.take(KolHalashonHttpError.BODY_EXCERPT_LIMIT),
                    )
                }
            }
            attempt++
        }
    }

    private fun isChallenge(response: HttpResponse, body: String): Boolean = isCloudflareChallenge(
        status = response.status.value,
        contentType = response.headers[HttpHeaders.ContentType],
        cfMitigated = response.headers[CF_MITIGATED_HEADER],
        body = body,
    )

    private fun rateLimited(operation: String, url: String, response: HttpResponse, status: Int) = KolHalashonRateLimitedError(
        operation = operation,
        url = url,
        status = status,
        retryAfterSeconds = response.headers[HttpHeaders.RetryAfter]?.toLongOrNull(),
    )

    private class Decoded<T>(val items: List<T>, val skipped: Int)

    private fun <W, T> decodeArray(operation: String, raw: String, serializer: KSerializer<W>, transform: (W) -> T): Decoded<T> {
        val array = try {
            json.parseToJsonElement(raw).jsonArray
        } catch (failure: SerializationException) {
            throw parseError(operation, raw, failure)
        } catch (failure: IllegalArgumentException) {
            throw parseError(operation, raw, failure)
        }
        var skipped = 0
        // One unreadable row must not cost the caller the whole page.
        val items = array.mapNotNull { element ->
            try {
                transform(json.decodeFromJsonElement(serializer, element))
            } catch (_: SerializationException) {
                skipped++
                null
            } catch (_: IllegalArgumentException) {
                skipped++
                null
            }
        }
        return Decoded(items, skipped)
    }

    private fun <W> decodeObject(operation: String, raw: String, serializer: KSerializer<W>): W = try {
        json.decodeFromString(serializer, raw)
    } catch (failure: SerializationException) {
        throw parseError(operation, raw, failure)
    } catch (failure: IllegalArgumentException) {
        throw parseError(operation, raw, failure)
    }

    private fun parseError(operation: String, raw: String, cause: Throwable) = KolHalashonParseError(
        what = "$operation response",
        rawExcerpt = raw.take(KolHalashonHttpError.BODY_EXCERPT_LIMIT),
        cause = cause,
    )

    private companion object {
        const val RAV_SHIURIM_PATH = "Search/WebSite_GetRavShiurim/"

        // No trailing slash, unlike the rav path: this is how the site itself spells it.
        const val FOLDER_SHIURIM_PATH = "Search/WebSite_GetShiurimUnderNode"
        const val SITE_KEY_HEADER = "authorization-site-key"
        const val BACKOFF_BASE_MILLIS = 500L
        const val HTTP_OK = 200
        const val HTTP_MULTIPLE_CHOICES = 300
        const val HTTP_NOT_FOUND = 404
        const val HTTP_SERVER_ERROR = 500
    }
}

/**
 * The audio URL of a shiur that is actually playable.
 *
 * @throws KolHalashonLockedError when the shiur is subscriber-only. The library will not hand out a
 *   URL for content the site marks as locked.
 */
public fun Shiur.playableAudioUrl(): String {
    if (isLocked) throw KolHalashonLockedError(fileId)
    return audioUrl
}
