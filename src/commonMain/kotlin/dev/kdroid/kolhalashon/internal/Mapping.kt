package dev.kdroid.kolhalashon.internal

import dev.kdroid.kolhalashon.KolHalashonUrls
import dev.kdroid.kolhalashon.MediaQuality
import dev.kdroid.kolhalashon.RavFolder
import dev.kdroid.kolhalashon.Shiur
import dev.kdroid.kolhalashon.ShiurLanguage
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * A .NET `TimeSpan` string: `"01:30:54"`, `"58:07"`, or `"01:30:54.1234567"`. Anything else,
 * including the server's Hebrew "unavailable", yields null rather than a throw or a zero.
 */
internal fun parseShiurDuration(raw: String?): Duration? {
    if (raw.isNullOrBlank()) return null
    val parts = raw.trim().split(':')
    if (parts.size !in 2..3) return null
    val head = parts.dropLast(1).map { it.trim().toIntOrNull() ?: return null }
    val tail = parts.last().trim().toDoubleOrNull() ?: return null
    if (head.any { it < 0 } || tail < 0) return null
    return if (head.size == 2) {
        head[0].hours + head[1].minutes + tail.seconds
    } else {
        head[0].minutes + tail.seconds
    }
}

/**
 * `"2026-08-18T21:37:19"`. The wire value carries no offset and no zone, so it stays a local
 * wall-clock time; converting it to an instant is the caller's decision.
 */
internal fun parseRecordDate(raw: String?): LocalDateTime? {
    if (raw.isNullOrBlank()) return null
    return runCatching { LocalDateTime.parse(raw) }.getOrNull()
}

internal fun ShiurWire.toShiur(siteBaseUrl: String, apiBaseUrl: String): Shiur {
    val id = requireNotNull(fileId) { "shiur has no FileId" }
    val qualities = buildSet {
        if (hasAudio == true) add(MediaQuality.AUDIO)
        if (hasVideo == true) add(MediaQuality.VIDEO)
        if (hasHdVideo == true) add(MediaQuality.HD_VIDEO)
        if (hasMarkerVideo == true) add(MediaQuality.MARKER_VIDEO)
    }
    return Shiur(
        fileId = id,
        ravId = userId,
        ravNameHebrew = userNameHebrew,
        ravNameEnglish = userNameEnglish,
        ravImageFileName = ravImageFileName,
        titleHebrew = titleHebrew,
        titleEnglish = titleEnglish,
        durationText = shiurDuration,
        duration = parseShiurDuration(shiurDuration),
        recordDate = parseRecordDate(recordDate),
        languageId = languageId,
        language = ShiurLanguage.fromId(languageId),
        mainTopicHebrew = mainTopicHebrew,
        mainTopicEnglish = mainTopicEnglish,
        folderId = folderId,
        categories = listOfNotNull(catDesc1, catDesc2).filter { it.isNotBlank() },
        categoriesEnglish = listOfNotNull(catDescEnglish1, catDescEnglish2).filter { it.isNotBlank() },
        categoryIds = listOfNotNull(catId1, catId2).filter { it.isNotBlank() },
        availableQualities = qualities,
        isLocked = isLocked == true,
        isWomenOnly = isWomenOnly == true,
        downloadDisabled = disableDownload == true,
        downloadCount = downloadCount,
        audioUrl = KolHalashonUrls.audio(id, apiBaseUrl),
        imageUrl = imageUrl(id, siteBaseUrl),
    )
}

/**
 * Which artwork the site would show, transcribed from the bundle's `getImgSrc`.
 *
 * Where the site substitutes its own logo asset this returns null, so a caller shows its own
 * placeholder rather than hotlinking a branded image it has no licence to.
 */
private fun ShiurWire.imageUrl(id: Long, siteBaseUrl: String): String? {
    val speakerIsNotARav = userNameHebrew?.let { RABBANIT in it || GVERET in it } == true
    val untitledPerson = imageType == CONDITIONAL_LOGO_IMAGE_TYPE && userNameHebrew?.contains(HARAV) != true
    if (imageType == LOGO_IMAGE_TYPE || speakerIsNotARav || untitledPerson) return null

    val preferPortrait = imageType == PORTRAIT_IMAGE_TYPE ||
        (imageType == VIDEO_OR_PORTRAIT_IMAGE_TYPE && hasVideo != true) ||
        queryType == LIVE_QUERY_TYPE
    return if (preferPortrait) {
        ravImageFileName?.let { KolHalashonUrls.ravImage(it, siteBaseUrl) }
    } else {
        KolHalashonUrls.thumbnail(id, siteBaseUrl)
    }
}

private const val VIDEO_OR_PORTRAIT_IMAGE_TYPE = 1
private const val LOGO_IMAGE_TYPE = 2
private const val PORTRAIT_IMAGE_TYPE = 3
private const val CONDITIONAL_LOGO_IMAGE_TYPE = 4
private const val LIVE_QUERY_TYPE = 100
private const val HARAV = "הרב "
private const val RABBANIT = "הרבנית"
private const val GVERET = "הגברת"

/** A JSON `null` must not become the four-character string "null". */
private fun JsonPrimitive?.textOrNull(): String? = this?.takeIf { it !is JsonNull }?.content

internal fun RavFolderWire.toRavFolder(): RavFolder {
    val id = requireNotNull(folderId) { "folder has no FolderId" }
    return RavFolder(
        folderId = id,
        ravId = ravId,
        catId = catId.textOrNull(),
        languageId = languageId,
        language = ShiurLanguage.fromId(languageId),
        name = ravMainFolder,
        labelHebrew = ravMainLabelHebrew,
        labelEnglish = ravMainLabelEnglish,
        leafCount = numberOfLeaves,
        hiddenFromPhone = hideFromPhone == true,
        hiddenFromWeb = hideFromWeb == true,
        hiddenFromKiosk = hideFromKiosk == true,
        accessCode = accessCode.textOrNull(),
    )
}
