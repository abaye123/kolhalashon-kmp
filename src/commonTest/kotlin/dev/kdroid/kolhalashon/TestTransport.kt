package dev.kdroid.kolhalashon

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.charsets.Charsets
import io.ktor.utils.io.core.toByteArray

/** Every request the fake transport saw, in order. Assertions read this instead of a live server. */
internal class RecordedCall(val request: HttpRequestData, val body: String)

internal class FakeTransport(private val handler: suspend MockRequestHandleScope.(RecordedCall) -> HttpResponseData) {
    val calls: MutableList<RecordedCall> = mutableListOf()

    fun client(): HttpClient = HttpClient(
        MockEngine { request ->
            val call = RecordedCall(request, request.bodyText())
            calls += call
            handler(call)
        },
    )
}

internal suspend fun HttpRequestData.bodyText(): String = (body as? io.ktor.http.content.TextContent)?.text ?: ""

/** Responds with JSON, which is what every real endpoint of this API does. */
internal fun MockRequestHandleScope.json(body: String, status: HttpStatusCode = HttpStatusCode.OK): HttpResponseData = respond(
    content = body.toByteArray(Charsets.UTF_8),
    status = status,
    headers = headersOf("Content-Type", "application/json; charset=utf-8"),
)

/** Responds the way Cloudflare does when it decides the caller is a bot. */
internal fun MockRequestHandleScope.cloudflareChallenge(withMarkerHeader: Boolean = true): HttpResponseData = respond(
    content = Fixtures.cloudflareChallenge.toByteArray(Charsets.UTF_8),
    status = HttpStatusCode.Forbidden,
    headers = if (withMarkerHeader) {
        headersOf(
            "Content-Type" to listOf("text/html; charset=UTF-8"),
            "cf-mitigated" to listOf("challenge"),
        )
    } else {
        headersOf("Content-Type", "text/html; charset=UTF-8")
    },
)

/** A client wired to a fake transport, with retry backoff kept out of the test's way. */
internal fun testClient(transport: FakeTransport, options: KolHalashonOptions = KolHalashonOptions(retries = 0)): KolHalashonClient =
    KolHalashonClient(options, transport.client())
