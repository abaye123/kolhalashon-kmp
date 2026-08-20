package dev.kdroid.kolhalashon

/**
 * A media rendition of a shiur. The ids are the site's `FileType` values.
 *
 * See [Shiur.availableQualities] for what a given shiur actually carries. Only [AUDIO] has a
 * publicly reachable URL ([KolHalashonUrls.audio]); video is served as HLS behind a per-file
 * location lookup, and downloads need a signed-in session. Neither is implemented here.
 */
public enum class MediaQuality(public val wireValue: Int) {
    AUDIO(1),
    VIDEO(2),
    HD_VIDEO(3),

    /** An annotated or whiteboard video track. */
    MARKER_VIDEO(4),
}
