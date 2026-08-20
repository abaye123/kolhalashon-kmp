package dev.kdroid.kolhalashon

import kotlinx.datetime.LocalDateTime
import kotlin.time.Duration

/**
 * One lecture as it appears in a list.
 *
 * Both titles are kept. The library will not pick a language for you: which one to show depends on
 * the caller's locale, and many Hebrew shiurim carry a Hebrew string in [titleEnglish] too.
 *
 * @property fileId the id everything else keys off, including [audioUrl].
 * @property ravId the `UserId` on the wire; the same number [KolHalashonClient.ravShiurim] takes.
 * @property durationText the raw `"01:30:54"` the server sent, unchanged and possibly not a duration
 *   at all.
 * @property duration [durationText] parsed, or `null` when it was absent or unparseable.
 * @property recordDate the wire value carries no timezone or offset, so it is parsed as a local
 *   wall-clock time in the studio's timezone. Do not convert it to an instant without picking a zone.
 * @property languageId the raw `LanguageId`, kept because the site's language list is open-ended.
 * @property language [languageId] resolved, or `null` for an id this library does not know.
 * @property categories the non-empty Hebrew category descriptions, outermost first.
 * @property audioUrl ready to hand to a media player.
 * @property imageUrl the artwork the site itself would show: the video still when the shiur has
 *   video, the rav's portrait otherwise.
 * @property isLocked the shiur needs a subscription. Callers that try to play it anyway should
 *   expect to be refused by the server.
 */
public data class Shiur(
    public val fileId: Long,
    public val ravId: Int?,
    public val ravNameHebrew: String?,
    public val ravNameEnglish: String?,
    public val ravImageFileName: String?,
    public val titleHebrew: String?,
    public val titleEnglish: String?,
    public val durationText: String?,
    public val duration: Duration?,
    public val recordDate: LocalDateTime?,
    public val languageId: Int?,
    public val language: ShiurLanguage?,
    public val mainTopicHebrew: String?,
    public val mainTopicEnglish: String?,
    public val folderId: Int?,
    public val categories: List<String>,
    public val categoriesEnglish: List<String>,
    public val categoryIds: List<String>,
    public val availableQualities: Set<MediaQuality>,
    public val isLocked: Boolean,
    public val isWomenOnly: Boolean,
    public val downloadDisabled: Boolean,
    public val downloadCount: Int?,
    public val audioUrl: String,
    public val imageUrl: String?,
) {
    /** Whether an audio rendition exists. Absence is rare but real, for video-only shiurim. */
    public val hasAudio: Boolean get() = MediaQuality.AUDIO in availableQualities
}
