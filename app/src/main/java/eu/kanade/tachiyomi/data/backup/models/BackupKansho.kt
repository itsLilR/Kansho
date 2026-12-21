package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

// KANSHO -->
/** Kanshō's per-entry data: pin/rating/auto-category flag, TMDB link and TMDB info incl. saved originals. */
@Serializable
data class BackupKanshoEntry(
    @ProtoNumber(1) var autoDone: Boolean = false,
    @ProtoNumber(2) var pinned: Boolean = false,
    @ProtoNumber(3) var rating: Int = 0,
    @ProtoNumber(4) var tmdbId: Long? = null,
    @ProtoNumber(5) var tmdbType: String? = null,
    @ProtoNumber(6) var info: BackupTmdbInfo? = null,
    @ProtoNumber(8) var server: String? = null,
    @ProtoNumber(7) var collections: List<String> = emptyList(),
    @ProtoNumber(9) var notify: Boolean = false,
    @ProtoNumber(10) var categoryOverride: String? = null,
)

@Serializable
data class BackupTmdbInfo(
    @ProtoNumber(1) var backdropUrl: String? = null,
    @ProtoNumber(2) var year: Long? = null,
    @ProtoNumber(3) var rating: Double? = null,
    @ProtoNumber(4) var voteCount: Long = 0,
    @ProtoNumber(5) var originCountry: String = "",
    @ProtoNumber(6) var castNames: String = "",
    @ProtoNumber(7) var applied: Boolean = false,
    @ProtoNumber(8) var prevTitle: String? = null,
    @ProtoNumber(9) var prevThumbnail: String? = null,
    @ProtoNumber(10) var prevDescription: String? = null,
    @ProtoNumber(11) var prevGenre: String? = null,
)
// <-- KANSHO
