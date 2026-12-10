package com.abhi.musicapp.library

import android.net.Uri

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val uri: Uri,
    val folder: String = "",
    /** When the file was added to the phone (seconds since 1970, MediaStore DATE_ADDED); 0 when unknown. */
    val dateAdded: Long = 0L,
    /** Album tag, "" when untagged. */
    val album: String = "",
    /** Track number within its disc (MediaStore TRACK % 1000), 0 when unknown. */
    val track: Int = 0,
)
