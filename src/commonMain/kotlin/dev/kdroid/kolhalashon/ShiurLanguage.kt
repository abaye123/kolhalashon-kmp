package dev.kdroid.kolhalashon

/**
 * Content language of a shiur.
 *
 * The ids are the site's own `LanguageId` values, transcribed from the site bundle's language enum.
 * [ANY] is the `-1` sentinel the site sends when no language filter is applied; it is a query input,
 * never a value the server reports back.
 *
 * The remote list is open-ended, so [fromId] returns `null` for an id this enum has not seen. Models
 * keep the raw id alongside the parsed value (see [Shiur.languageId]) so nothing is ever lost.
 */
public enum class ShiurLanguage(public val id: Int) {
    ANY(-1),
    HEBREW(1),
    ENGLISH(2),
    YIDDISH(3),
    FRENCH(4),
    SPANISH(5),
    RUSSIAN(6),
    BUKHARI(7),
    HUNGARIAN(8),
    PORTUGUESE(9),
    PERSIAN(10),
    DUTCH(11),
    POLISH(12),
    GERMAN(13),
    GEORGIAN(14),
    SWISS_GERMAN(15),
    FLEMISH(16),
    ITALIAN(17),
    MOROCCAN(18),
    ;

    public companion object {
        /** The [ShiurLanguage] with this wire id, or `null` if the site has added one since. */
        public fun fromId(id: Int?): ShiurLanguage? = entries.firstOrNull { it.id == id }
    }
}
