package com.aniflow.provider.core.model

/**
 * Generic provider category hierarchy (Section 31 & 32).
 * Strictly provider-agnostic. Provider-specific categories (e.g. Nyaa 1_2)
 * map to/from this generic model.
 */
sealed interface ProviderCategory {
    val id: String
    val displayName: String

    object All : ProviderCategory {
        override val id: String = "all"
        override val displayName: String = "All Categories"
    }

    sealed class Anime(
        override val id: String,
        override val displayName: String
    ) : ProviderCategory {
        object AllAnime : Anime("anime_all", "Anime - All")
        object EnglishTranslated : Anime("anime_en", "Anime - English-translated")
        object NonEnglishTranslated : Anime("anime_non_en", "Anime - Non-English-translated")
        object Raw : Anime("anime_raw", "Anime - Raw")
        object MusicVideo : Anime("anime_amv", "Anime - Music Video")
    }

    sealed class NonAnime(
        override val id: String,
        override val displayName: String
    ) : ProviderCategory {
        object Manga : NonAnime("literature_manga", "Literature / Manga")
        object LiteratureEnglish : NonAnime("literature_en", "Literature - English-translated")
        object LiteratureNonEnglish : NonAnime("literature_non_en", "Literature - Non-English-translated")
        object LiteratureRaw : NonAnime("literature_raw", "Literature - Raw")

        object Audio : NonAnime("audio", "Audio / Music")
        object AudioLossless : NonAnime("audio_lossless", "Audio - Lossless")
        object AudioLossy : NonAnime("audio_lossy", "Audio - Lossy")

        object Pictures : NonAnime("pictures", "Pictures / Graphics")
        object PicturesGraphics : NonAnime("pictures_graphics", "Pictures - Graphics")
        object PicturesPhotos : NonAnime("pictures_photos", "Pictures - Photos")

        object LiveAction : NonAnime("live_action", "Live Action")
        object LiveActionEnglish : NonAnime("live_action_en", "Live Action - English-translated")
        object LiveActionIdolPromo : NonAnime("live_action_idol_pv", "Live Action - Idol/Promotional Video")
        object LiveActionNonEnglish : NonAnime("live_action_non_en", "Live Action - Non-English-translated")
        object LiveActionRaw : NonAnime("live_action_raw", "Live Action - Raw")

        object Software : NonAnime("software", "Software / Games")
        object SoftwareApplications : NonAnime("software_apps", "Software - Applications")
        object SoftwareGames : NonAnime("software_games", "Software - Games")
    }

    data class Custom(
        override val id: String,
        override val displayName: String
    ) : ProviderCategory

    companion object {
        val ANIME_ENGLISH: ProviderCategory = Anime.EnglishTranslated
        val ANIME_NON_ENGLISH: ProviderCategory = Anime.NonEnglishTranslated
        val ANIME_RAW: ProviderCategory = Anime.Raw
        val ANIME_ALL: ProviderCategory = Anime.AllAnime
        val ALL: ProviderCategory = All

        fun fromCode(rawCode: String?): ProviderCategory = when (val code = rawCode?.trim()) {
            null, "", "0_0", "all" -> All
            "1_0", "anime_all" -> Anime.AllAnime
            "1_1", "anime_amv" -> Anime.MusicVideo
            "1_2", "anime_en" -> Anime.EnglishTranslated
            "1_3", "anime_non_en" -> Anime.NonEnglishTranslated
            "1_4", "anime_raw" -> Anime.Raw
            "2_0", "audio" -> NonAnime.Audio
            "2_1", "audio_lossless" -> NonAnime.AudioLossless
            "2_2", "audio_lossy" -> NonAnime.AudioLossy
            "3_0", "literature_manga" -> NonAnime.Manga
            "3_1", "literature_en" -> NonAnime.LiteratureEnglish
            "3_2", "literature_non_en" -> NonAnime.LiteratureNonEnglish
            "3_3", "literature_raw" -> NonAnime.LiteratureRaw
            "4_0", "live_action" -> NonAnime.LiveAction
            "4_1", "live_action_en" -> NonAnime.LiveActionEnglish
            "4_2", "live_action_idol_pv" -> NonAnime.LiveActionIdolPromo
            "4_3", "live_action_non_en" -> NonAnime.LiveActionNonEnglish
            "4_4", "live_action_raw" -> NonAnime.LiveActionRaw
            "5_0", "pictures" -> NonAnime.Pictures
            "5_1", "pictures_graphics" -> NonAnime.PicturesGraphics
            "5_2", "pictures_photos" -> NonAnime.PicturesPhotos
            "6_0", "software" -> NonAnime.Software
            "6_1", "software_apps" -> NonAnime.SoftwareApplications
            "6_2", "software_games" -> NonAnime.SoftwareGames
            else -> Custom(id = code, displayName = code)
        }
    }
}
