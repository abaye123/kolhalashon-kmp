package dev.kdroid.kolhalashon

/**
 * Sort order for a rav's shiurim, sent as the search body's `SearchOrder`.
 *
 * The site has no named enum for these; it carries a per-page list of allowed ids, and a rav page is
 * allowed `7, 1, 4, 5, 6, 8, 9` with `7` first and therefore default. The human labels live in a
 * translation asset rather than in the code, so what the other ids mean is genuinely unknown and is
 * not guessed at here.
 */
public enum class SearchOrder(public val wireValue: Int) {
    /** The server's own default ordering, used when no order is specified at all. */
    DEFAULT(-1),

    /**
     * The site's default on a rav page.
     *
     * The name is empirically determined, not documented: a live call with this value put a shiur
     * recorded two days earlier at the top of the response. Nothing in the site's source states it.
     */
    NEWEST_FIRST(7),
}
