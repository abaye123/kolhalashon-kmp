package dev.kdroid.kolhalashon

/**
 * One top-level folder in a rav's library. The site uses these as the tabs on a rav's page.
 *
 * @property leafCount the number of items directly under the folder, as the server counts them.
 * @property hiddenFromWeb the site hides this folder on the web. It is exposed rather than filtered
 *   out, because a phone or kiosk client may legitimately want a different set.
 * @property accessCode kept as text because the server has been seen to send it both quoted and
 *   unquoted. `null` or `"0"` means no restriction.
 */
public data class RavFolder(
    public val folderId: Int,
    public val ravId: Int?,
    public val catId: String?,
    public val languageId: Int?,
    public val language: ShiurLanguage?,
    public val name: String?,
    public val labelHebrew: String?,
    public val labelEnglish: String?,
    public val leafCount: Int?,
    public val hiddenFromPhone: Boolean,
    public val hiddenFromWeb: Boolean,
    public val hiddenFromKiosk: Boolean,
    public val accessCode: String?,
)
