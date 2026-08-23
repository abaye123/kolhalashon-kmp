# kolhalashon-kmp

A Kotlin Multiplatform client for the public Kol Halashon (קול הלשון) content API.

Targets Android, JVM, JS (browser and Node) and Wasm/JS. No Compose, no UI, no Android framework
APIs: this is a data-access library and nothing else.

Not affiliated with, endorsed by, or connected to Kol Halashon. It reads publicly reachable
endpoints only, sends no credentials, and honours the `IsLocked` flag rather than working around it.

---

## Install

### JitPack

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        mavenCentral()
        maven("https://jitpack.io")
    }
}
```

```kotlin
// build.gradle.kts
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("com.github.kdroidFilter:kolhalashon-kmp:0.2.0")
        }
    }
}
```

A `jitpack.yml` is checked in, so the build needs no credentials and no configuration on your side.
It skips the Android target, which JitPack's image has no SDK for; the JVM, JS and Wasm artifacts are
all published.

### GitHub Packages

```kotlin
// settings.gradle.kts
maven("https://maven.pkg.github.com/kdroidFilter/kolhalashon-kmp") {
    credentials {
        username = providers.gradleProperty("gpr.user").get()
        password = providers.gradleProperty("gpr.key").get() // a PAT with read:packages
    }
}
```

then `implementation("dev.kdroid:kolhalashon:0.2.0")`.

To publish there yourself, set `gpr.user` and `gpr.key` (or the `GITHUB_ACTOR` and `GITHUB_TOKEN`
environment variables) and run:

```
./gradlew publishAllPublicationsToGitHubPackagesRepository
```

### Building without an Android SDK

```
./gradlew build -Pkolhalashon.android=false
```

---

## Quickstart

Play the newest shiur of rav 674 (הרב אלימלך בידרמן):

```kotlin
import dev.kdroid.kolhalashon.*

suspend fun playNewest(player: MyPlayer) {
    KolHalashonClient().use { client ->
        val newest = client.ravShiurim(ShiurQuery(ravId = 674)).items.first()
        println("${newest.titleHebrew} - ${newest.durationText}")
        player.play(newest.playableAudioUrl())
    }
}
```

Walk a rav's entire catalogue without loading it into memory:

```kotlin
client.allRavShiurim(ShiurQuery(ravId = 674))
    .filter { it.hasAudio && !it.isLocked }
    .take(100)
    .collect { println(it.audioUrl) }
```

Build a playable URL with no client and no network at all:

```kotlin
val url = KolHalashonUrls.audio(fileId = 42740657)
```

---

## API surface

### `KolHalashonClient`

| Member | Returns | Notes |
|---|---|---|
| `ravShiurim(query: ShiurQuery)` | `ShiurPage` | one page of a rav's shiurim |
| `ravShiurimCount(ravId, language = options.language)` | `Int` | the only total the API reports |
| `allRavShiurim(query, concurrency = 1)` | `Flow<Shiur>` | cold, lazy, cancellable; see below |
| `ravFolders(ravId, language = options.language)` | `List<RavFolder>` | a rav's top-level folders |
| `shiurimUnderFolder(folderId, fromRow = 0, rowsPerPage = 24, order, language)` | `ShiurPage` | one page of the shiurim inside a folder |
| `allShiurimUnderFolder(folderId, fromRow = 0, rowsPerPage = 24, order, language)` | `Flow<Shiur>` | cold, lazy, cancellable; sequential only |
| `close()` | | closes the pool unless the client was injected |

`KolHalashonClient` implements `AutoCloseable`, so `use { }` works. One instance owns one connection
pool; build it once and share it rather than creating one per request.

`allRavShiurim` fetches nothing until collected, fetches no page until the previous one is consumed,
and stops when the server returns a short page. Passing `concurrency > 1` first asks for the total,
then fetches up to `options.maxConcurrency` pages at a time and **does not preserve order**.

`shiurimUnderFolder` lists what is inside one of the folders `ravFolders` returns; it is the same
search endpoint as `ravShiurim` with the folder id in place of the rav id, so pages, ordering and
error handling behave identically. `allShiurimUnderFolder` walks those pages the lazy way
`allRavShiurim` does, but has no `concurrency` parameter: parallel paging needs a total to stop at,
and the API reports a count for a rav only, never for a folder.

### `KolHalashonUrls` (pure, no I/O, no client)

| Member | Result for the examples below |
|---|---|
| `audio(fileId)` | `https://srv.kolhalashon.com/api/files/GetMp3FileToPlay/42740657` |
| `thumbnail(fileId, webp = false)` | `https://www.kolhalashon.com/imgs/VideoThumbNails/42740/42740657.jpg` |
| `ravImage(imageFileName)` | `https://www.kolhalashon.com/imgs/Ravs/0674.jpg` |
| `ravImage(ravId)` | `https://www.kolhalashon.com/imgs/Ravs/0674.jpg` |
| `shiurPage(fileId, lang = "he")` | `https://www.kolhalashon.com/he/regularSite/playShiur/42740657/-1/0/false` |
| `ravPage(ravId, lang = "he")` | `https://www.kolhalashon.com/he/regularSite/ravs/674` |

The file id is zero-padded to eight digits and grouped into a folder named after the first five of
them; both algorithms are transcribed from the site's own code and pinned by tests.

### Models

`Shiur`, `ShiurPage`, `ShiurQuery`, `RavFolder`, and the `SearchOrder`, `ShiurLanguage` and
`MediaQuality` enums. Every model is an immutable data class using idiomatic camelCase; the API's
Pascal-cased wire vocabulary never reaches you.

Derived at parse time: `duration` (a `kotlin.time.Duration`, `null` when the server sends something
unparseable rather than throwing or reporting zero), `recordDate` (a `LocalDateTime` - **the wire
value carries no timezone, so it is a local wall-clock time**; do not convert it to an instant
without choosing a zone), `categories`, `availableQualities`, `audioUrl` and `imageUrl`.

Both titles are always kept as `titleHebrew` and `titleEnglish`. The library will not pick one for
you: many Hebrew shiurim carry Hebrew text in the English field.

Unknown wire fields are ignored, and a single unreadable row in a page is skipped rather than
failing the page. `ShiurPage.skippedMalformed` tells you when that happened.

### Configuration

```kotlin
KolHalashonClient(
    KolHalashonOptions(
        baseUrl = KolHalashonUrls.API_BASE_URL,   // or SITE_API_BASE_URL, see below
        userAgent = KolHalashonOptions.DEFAULT_USER_AGENT,
        language = ShiurLanguage.ANY,
        timeoutMillis = 30_000,
        retries = 2,                              // idempotent GETs only, exponential backoff
        maxConcurrency = 4,
        minRequestIntervalMillis = 0,             // raise this before bulk walks
    ),
    httpClient = myOwnKtorClient,                 // optional: share a pool, or inject MockEngine
)
```

There are two API hosts. `https://srv.kolhalashon.com/api/` is the default and is the one this
library was verified against; `https://www.kolhalashon.com/api/` is what the website itself uses and
is available as `KolHalashonUrls.SITE_API_BASE_URL`. They serve the same endpoints and sit behind
separate Cloudflare configurations, so the second is worth trying if the first turns you away.

### Errors

Every failure is a `KolHalashonError`. Nothing else escapes a call: transport and serialization
exceptions are both wrapped, and every message names the operation and the id involved.

| Type | Meaning |
|---|---|
| `KolHalashonHttpError` | an unusable response; `status` is `null` when no response arrived at all |
| `KolHalashonRateLimitedError` | Cloudflare bot protection, see below |
| `KolHalashonParseError` | the response was not what the endpoint is supposed to return |
| `KolHalashonNotFoundError` | `404`, or an empty detail response |
| `KolHalashonLockedError` | the shiur needs a subscription (`IsLocked`) |

---

## The site key is not a secret

Every request carries `authorization-site-key: Bearer <7 base36 characters>`. The website generates
that value client-side with `Math.random().toString(36).slice(2,9)` on every request, and the server
does not validate it: any seven characters are accepted, and the header only has to be present at
all. This library generates a fresh one per request for the same reason. There is nothing here to
leak and nothing to rotate.

## Cloudflare, rate limiting and the 403 that is not an auth failure

Both API hosts sit behind Cloudflare Bot Management. A burst of automated requests from one address
trips an interstitial challenge, served as **`HTTP 403` with an HTML body reading "Just a moment..."**
and a `cf-mitigated: challenge` header. It looks exactly like an authorization failure and is
nothing of the sort: no credential exists that would fix it, and once tripped, *every* request from
that address is challenged, including ones that succeeded seconds earlier.

This library detects that case and raises `KolHalashonRateLimitedError` rather than a generic HTTP
error, and it never retries it automatically, because retrying is what keeps the block alive.

```kotlin
try {
    client.ravShiurim(query)
} catch (rateLimited: KolHalashonRateLimitedError) {
    scheduleRetryIn(rateLimited.retryAfterSeconds ?: 600)
}
```

If you are walking a large catalogue, set `minRequestIntervalMillis` to 1000 or more and leave
`concurrency` at 1. Bursts are what trip it.

## CORS: this will not work from a browser page

Media and API responses are sent with `access-control-allow-origin: https://www.kolhalashon.com`.
Any browser origin that is not the site itself is refused by the browser, so the `js(browser)` and
`wasmJs(browser)` targets of this library **cannot reach the API directly**. They compile and the URL
builders work, but every request needs a same-origin proxy that you host. Point `baseUrl` at it:

```kotlin
KolHalashonOptions(baseUrl = "https://my-proxy.example/kolhalashon/")
```

The same applies to the audio URL when it is loaded by `fetch`. A plain `<audio src>` element is not
subject to CORS and generally plays, but anything that reads the bytes in JavaScript is.

---

## Not implemented

These endpoints exist in the site's own JavaScript but were never observed returning `200`, so they
are deliberately absent rather than shipped as a guess. They are the natural next additions once the
API is reachable again long enough to confirm them.

| Endpoint | Would give you | Why not shipped |
|---|---|---|
| `TblShiurimLists/WebSite_GetShiurDetails/{fileId}` | `shiurDetails(fileId)` | never verified live |
| `Search/WebSite_GetSearchItems/{keyword}/...` | `search(keyword)` | never verified live |
| `Ravs/GetRavGenaralInfo/{ravId}`, `Ravs/GetRavBasicProp/{ravId}/{isEnglish}/` | `rav(ravId)` | never verified live. Note the second segment is a **boolean**, not a language code; passing `he` returns `400` |
| `Ravs/GetRavsNames`, `Ravs/GetRavsWithDonation/...` | listing all ravs | never verified live |
| `Ravs/GetRavCatListDesc/{a}/{b}/{c}/{d}` | a rav's category list | four positional parameters with no caller anywhere in the site's code; meanings unknown |
| `files/getLocationOfFileToVideo/{fileId}` plus the HLS template | video playback | needs a cookie session |
| `files/GetFileDownload/...` | downloads | needs a signed-in session and a per-file key |
| `Accounts/UserLogin/` and everything behind it | subscriber content | out of scope: this library sends no credentials |

Two more caveats about what *is* shipped:

- **Category filtering is not offered.** The search body has a `FiltersArray`, but its element shape
  was never confirmed end to end, and a filter that silently does nothing is worse than a missing one.
- **`ShiurQuery.language` is best-effort.** It is sent as the body's `LangID`. The website filters a
  rav's shiurim by language through the unconfirmed facet array instead, so with anything other than
  `ShiurLanguage.ANY` the server's behaviour is unverified. With the default, the request body is
  byte for byte the one that is known to work.

---

## Development

```
./gradlew build              # compiles every target and runs the offline tests
./gradlew ktlintCheck detekt # style and static analysis
```

Offline tests run against `MockEngine` and the checked-in fixtures under `fixtures/`; see
`fixtures/README.md` for the provenance of each one. They need no network and are what CI runs.

The live suite in `src/jvmTest` is skipped unless `KOLHALASHON_LIVE=1` is set. It hits rav 674, spaces
its requests, and exists to document reality; nothing in CI depends on it.

Browser test tasks (`jsBrowserTest`, `wasmJsBrowserTest`) are disabled because they need a real Chrome.
The same `commonTest` suite runs headlessly on `jvmTest` and `jsNodeTest`.
