package dev.kdroid.kolhalashon.internal

import dev.kdroid.kolhalashon.ShiurQuery
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The body of `POST Search/WebSite_GetRavShiurim/`.
 *
 * Sixteen of these eighteen fields are the site's "no filter" sentinels and never vary: the search
 * endpoint is shared with the site's Gemara, Moed and Parasha browsers, and it expects every one of
 * their filter slots to be present even when a rav page is what is being asked for. `-1` is the
 * sentinel throughout. This is the one place they are written down, so [ShiurQuery] can stay small.
 */
@Serializable
internal data class RavShiurimRequest(
    @SerialName("GeneralID") val generalId: Int,
    @SerialName("FromRow") val fromRow: Int,
    @SerialName("NumOfRows") val numOfRows: Int,
    @SerialName("SearchOrder") val searchOrder: Int,
    @SerialName("LangID") val langId: Int = NO_FILTER,
    // Misspelled on the wire, and pinned: the site's own GetRavShiurim assigns -1 to it
    // unconditionally before posting, so sending anything else would leave the known-good body.
    @SerialName("PrefferedLanguage") val prefferedLanguage: Int = NO_FILTER,
    @SerialName("QueryType") val queryType: Int = NO_FILTER,
    @SerialName("MasechetID") val masechetId: Int = NO_FILTER,
    @SerialName("DafNo") val dafNo: Int = NO_FILTER,
    @SerialName("MasechetIDY") val masechetIdY: Int = NO_FILTER,
    @SerialName("DafNoY") val dafNoY: Int = NO_FILTER,
    @SerialName("MasechetIDYOz") val masechetIdYOz: Int = NO_FILTER,
    @SerialName("DafNoYOz") val dafNoYOz: Int = NO_FILTER,
    @SerialName("MoedID") val moedId: Int = NO_FILTER,
    @SerialName("ParashaID") val parashaId: Int = NO_FILTER,
    @SerialName("EnglishDisplay") val englishDisplay: Boolean = false,
    // The site fills this with category filter objects, not strings. Their shape was never
    // confirmed, so this library only ever sends the empty array.
    @SerialName("FiltersArray") val filtersArray: List<String> = emptyList(),
    @SerialName("FilterSwitch") val filterSwitch: String = FILTER_SWITCH,
) {
    companion object {
        /** The site's "this filter slot is unset" value, used for every id field. */
        const val NO_FILTER: Int = -1

        /**
         * A positional bitmask over the server's facet types, saying which facet groups to compute.
         * The site builds it as 100 slots minus one spliced-out entry, so all-facets-on is 99 ones,
         * which is byte for byte what the browser sends. The server does not validate the length
         * (95 and 111 are both known to work), but there is no reason to send anything else.
         */
        const val FILTER_SWITCH_LENGTH: Int = 99

        val FILTER_SWITCH: String = "1".repeat(FILTER_SWITCH_LENGTH)

        fun from(query: ShiurQuery): RavShiurimRequest = RavShiurimRequest(
            generalId = query.ravId,
            fromRow = query.fromRow,
            numOfRows = query.rowsPerPage,
            searchOrder = query.order.wireValue,
            langId = query.language.id,
        )
    }
}
