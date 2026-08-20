package dev.kdroid.kolhalashon

/**
 * What to ask for from [KolHalashonClient.ravShiurim].
 *
 * The remote search body has eighteen fields, sixteen of which are "no filter" sentinels. Hiding
 * them is this type's whole job: see `internal/RavShiurimRequest.kt` for the sentinels and why they
 * are what they are.
 *
 * There is deliberately no category filter here. The wire body has a `FiltersArray`, but its element
 * shape was never confirmed, and a field that silently does nothing is worse than a missing one.
 *
 * @param ravId the rav, sent as `GeneralID`. Rav 674 is הרב אלימלך בידרמן.
 * @param fromRow zero-based offset of the first row.
 * @param rowsPerPage how many rows per request. The site uses 24 here and is known to accept 500
 *   elsewhere; the true server ceiling has never been established, so large values are at your risk.
 * @param language sent as the body's `LangID`. Filtering a rav's shiurim by language is the one part
 *   of this query that has never been confirmed end to end: the site filters language through a facet
 *   array whose element shape was never captured, and it pins the body's other language field to the
 *   "no filter" sentinel. With the default [ShiurLanguage.ANY] the body is byte for byte the one that
 *   is known to work.
 */
public data class ShiurQuery(
    public val ravId: Int,
    public val fromRow: Int = 0,
    public val rowsPerPage: Int = DEFAULT_ROWS_PER_PAGE,
    public val order: SearchOrder = SearchOrder.NEWEST_FIRST,
    public val language: ShiurLanguage = ShiurLanguage.ANY,
) {
    init {
        require(fromRow >= 0) { "fromRow must not be negative, was $fromRow" }
        require(rowsPerPage > 0) { "rowsPerPage must be positive, was $rowsPerPage" }
    }

    public companion object {
        /** The page size the website itself uses. */
        public const val DEFAULT_ROWS_PER_PAGE: Int = 24
    }
}
