package dev.kdroid.kolhalashon.internal

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

/**
 * The wire shapes, kept strictly internal so the Pascal-cased server vocabulary never reaches a
 * caller. Everything is nullable with a default: the API adds and removes fields without notice, and
 * a missing field must never be fatal.
 */
@Serializable
internal data class ShiurWire(
    @SerialName("FileId") val fileId: Long? = null,
    @SerialName("UserId") val userId: Int? = null,
    @SerialName("UserNameHebrew") val userNameHebrew: String? = null,
    @SerialName("UserNameEnglish") val userNameEnglish: String? = null,
    @SerialName("RavImageFileName") val ravImageFileName: String? = null,
    @SerialName("ShiurDuration") val shiurDuration: String? = null,
    @SerialName("TitleHebrew") val titleHebrew: String? = null,
    @SerialName("TitleEnglish") val titleEnglish: String? = null,
    @SerialName("LanguageId") val languageId: Int? = null,
    @SerialName("MainTopicHebrew") val mainTopicHebrew: String? = null,
    @SerialName("MainTopicEnglish") val mainTopicEnglish: String? = null,
    @SerialName("RecordDate") val recordDate: String? = null,
    @SerialName("FolderId") val folderId: Int? = null,
    @SerialName("ImageType") val imageType: Int? = null,
    @SerialName("QueryType") val queryType: Int? = null,
    @SerialName("HasAudio") val hasAudio: Boolean? = null,
    @SerialName("HasVideo") val hasVideo: Boolean? = null,
    @SerialName("HasHdVideo") val hasHdVideo: Boolean? = null,
    @SerialName("HasMarkerVideo") val hasMarkerVideo: Boolean? = null,
    @SerialName("CatId1") val catId1: String? = null,
    @SerialName("CatDesc1") val catDesc1: String? = null,
    @SerialName("CatDescEnglish1") val catDescEnglish1: String? = null,
    @SerialName("CatId2") val catId2: String? = null,
    @SerialName("CatDesc2") val catDesc2: String? = null,
    @SerialName("CatDescEnglish2") val catDescEnglish2: String? = null,
    @SerialName("DisableDownload") val disableDownload: Boolean? = null,
    @SerialName("IsLocked") val isLocked: Boolean? = null,
    @SerialName("DownloadCount") val downloadCount: Int? = null,
    @SerialName("IsWomenOnly") val isWomenOnly: Boolean? = null,
)

@Serializable
internal data class RavFolderWire(
    @SerialName("FolderId") val folderId: Int? = null,
    @SerialName("CatId") val catId: JsonPrimitive? = null,
    @SerialName("LanguageId") val languageId: Int? = null,
    @SerialName("RavId") val ravId: Int? = null,
    @SerialName("RavMainFolder") val ravMainFolder: String? = null,
    @SerialName("RavMainLabelHebrew") val ravMainLabelHebrew: String? = null,
    @SerialName("RavMainLabelEnglish") val ravMainLabelEnglish: String? = null,
    @SerialName("NumberOfLeaves") val numberOfLeaves: Int? = null,
    @SerialName("HideFromPhone") val hideFromPhone: Boolean? = null,
    @SerialName("HideFromWeb") val hideFromWeb: Boolean? = null,
    @SerialName("HideFromKiosk") val hideFromKiosk: Boolean? = null,
    // Seen as a bare 0 but also as a quoted code, so it is decoded without committing to a type.
    @SerialName("AccessCode") val accessCode: JsonPrimitive? = null,
)

/**
 * The API's general-purpose scalar envelope. Several endpoints return one of these and put the
 * answer in whichever field fits, leaving the rest at their zero values.
 */
@Serializable
internal data class ScalarWire(
    @SerialName("VarLong") val varLong: Long? = null,
    @SerialName("VarInt") val varInt: Int? = null,
    @SerialName("VarBool") val varBool: Boolean? = null,
    @SerialName("VarString") val varString: String? = null,
)
