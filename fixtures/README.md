# Fixtures

Every file here is fed to the offline test suite. The `generateFixtures` Gradle task lifts them into
a generated Kotlin source file so that Kotlin/JS and Kotlin/Wasm tests can read them too.

| File | Provenance |
|---|---|
| `ravShiurim.json` | Captured from `POST Search/WebSite_GetRavShiurim/` for rav 674. Trimmed: the real response carries 24 items, this one carries three. The first is byte-faithful; the second is the first with a few fields varied to exercise nullability; the third is deliberately malformed to prove a bad item does not sink the page. |
| `ravShiurimCount.json` | Captured from `GET Ravs/WebSite_GetRavShiurimCount/674/-1`, unmodified. |
| `ravFolders.json` | Reconstructed, **not** a byte capture. The field names and types come from an observed `GET Ravs/GetRavMainFolders/{ravId}/{languageId}` response, but the response body itself was not kept and the endpoint was Cloudflare-challenged when the fixture was written. Replace it with a real capture when the API is reachable again. |
| `cloudflareChallenge.html` | Captured from a real `HTTP 403` challenge on `GET Ravs/GetRavMainFolders/674/-1`, trimmed in the middle of the inline stylesheet. The `<title>Just a moment...</title>` and the surrounding markup are as served. |
