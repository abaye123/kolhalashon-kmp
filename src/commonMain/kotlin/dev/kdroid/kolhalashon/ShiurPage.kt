package dev.kdroid.kolhalashon

/**
 * One page of [Shiur] results, plus enough context to ask for the next one.
 *
 * @property skippedMalformed how many rows the server sent that could not be understood. They are
 *   dropped rather than thrown, so a single bad row never costs you the page, but the count is
 *   surfaced so a caller can notice the wire format drifting.
 */
public data class ShiurPage(
    public val items: List<Shiur>,
    public val fromRow: Int,
    public val rowsPerPage: Int,
    public val skippedMalformed: Int,
) {
    /**
     * Whether another page is worth asking for.
     *
     * The API reports no total inside the search response, so the only signal is a short page. Both
     * the site and this library treat "fewer rows than requested" as the end of the list.
     */
    public val hasMore: Boolean get() = items.size + skippedMalformed >= rowsPerPage

    /** The [ShiurQuery.fromRow] for the following page. */
    public val nextFromRow: Int get() = fromRow + rowsPerPage
}
