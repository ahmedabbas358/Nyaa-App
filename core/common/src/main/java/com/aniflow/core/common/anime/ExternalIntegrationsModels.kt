package com.aniflow.core.common.anime

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

enum class AniSkipType(val apiKey: String, val labelEn: String, val labelAr: String) {
    OP("op", "Skip Opening", "تخطي البداية"),
    ED("ed", "Skip Ending", "تخطي النهاية"),
    RECAP("recap", "Skip Recap", "تخطي الملخص"),
    MIXED_OP("mixed-op", "Skip Opening", "تخطي البداية"),
    MIXED_ED("mixed-ed", "Skip Ending", "تخطي النهاية");

    companion object {
        fun fromApiKey(raw: String?): AniSkipType? =
            entries.firstOrNull { it.apiKey.equals(raw?.trim(), ignoreCase = true) }
    }
}

data class AniSkipInterval(
    val type: AniSkipType,
    val startTimeSec: Double,
    val endTimeSec: Double,
    val episodeLengthSec: Double? = null
) {
    fun containsMs(positionMs: Long): Boolean {
        val sec = positionMs / 1000.0
        return endTimeSec > startTimeSec && sec >= startTimeSec && sec < (endTimeSec - 0.5)
    }
}

object AniSkipJsonParser {
    fun parse(rawJson: String?): List<AniSkipInterval> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val root = lenientJson.parseToJsonElement(rawJson).jsonObject
            if (root["found"]?.jsonPrimitive?.booleanOrNull == false) return emptyList()
            val results = root["results"]?.jsonArray ?: return emptyList()
            results.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val type = AniSkipType.fromApiKey(obj["skipType"]?.jsonPrimitive?.contentOrNull) ?: return@mapNotNull null
                val interval = obj["interval"] as? JsonObject ?: return@mapNotNull null
                val start = interval["startTime"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                val end = interval["endTime"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                if (end <= start) return@mapNotNull null
                val epLen = obj["episodeLength"]?.jsonPrimitive?.doubleOrNull
                AniSkipInterval(
                    type = type,
                    startTimeSec = start,
                    endTimeSec = end,
                    episodeLengthSec = epLen
                )
            }.sortedBy { it.startTimeSec }
        }.getOrDefault(emptyList())
    }
}

data class SeaDexReleasePick(
    val anilistId: Int,
    val releaseGroup: String,
    val infoHash: String?,
    val isBest: Boolean,
    val isDualAudio: Boolean,
    val tracker: String?,
    val notes: String?
)

object SeaDexJsonParser {
    fun parse(rawJson: String?): List<SeaDexReleasePick> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val root = lenientJson.parseToJsonElement(rawJson).jsonObject
            val items = root["items"]?.jsonArray ?: return emptyList()
            val picks = mutableListOf<SeaDexReleasePick>()
            for (entryEl in items) {
                val entry = entryEl as? JsonObject ?: continue
                val alId = entry["alID"]?.jsonPrimitive?.intOrNull ?: continue
                val entryNotes = entry["notes"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val expand = entry["expand"] as? JsonObject
                val trs: JsonArray = expand?.get("trs") as? JsonArray ?: JsonArray(emptyList())
                for (trEl in trs) {
                    val tr = trEl as? JsonObject ?: continue
                    val group = tr["releaseGroup"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    if (group.isBlank()) continue
                    val hash = tr["infoHash"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    val isBest = tr["isBest"]?.jsonPrimitive?.booleanOrNull == true
                    val dualAudio = tr["dualAudio"]?.jsonPrimitive?.booleanOrNull == true
                    val tracker = tr["tracker"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    picks += SeaDexReleasePick(
                        anilistId = alId,
                        releaseGroup = group,
                        infoHash = hash,
                        isBest = isBest,
                        isDualAudio = dualAudio,
                        tracker = tracker,
                        notes = entryNotes
                    )
                }
            }
            picks.sortedWith(
                compareByDescending<SeaDexReleasePick> { it.isBest }
                    .thenByDescending { it.isDualAudio }
                    .thenBy { it.releaseGroup.lowercase() }
            )
        }.getOrDefault(emptyList())
    }
}

data class EpisodeGuideEntry(
    val episodeNumber: Int,
    val title: String?,
    val titleJapanese: String?,
    val airedDate: String?,
    val isFiller: Boolean,
    val isRecap: Boolean,
    val score: Double?
)

data class JikanEpisodeGuidePage(
    val entries: Map<Int, EpisodeGuideEntry>,
    val hasNextPage: Boolean
)

object JikanEpisodeGuideParser {
    fun parsePage(rawJson: String?): JikanEpisodeGuidePage {
        if (rawJson.isNullOrBlank()) return JikanEpisodeGuidePage(emptyMap(), false)
        return runCatching {
            val root = lenientJson.parseToJsonElement(rawJson).jsonObject
            val hasNext = (root["pagination"] as? JsonObject)
                ?.get("has_next_page")?.jsonPrimitive?.booleanOrNull == true
            val dataArr: JsonArray = root["data"] as? JsonArray ?: return@runCatching JikanEpisodeGuidePage(emptyMap(), hasNext)
            val map = linkedMapOf<Int, EpisodeGuideEntry>()
            for (el: JsonElement in dataArr) {
                val obj = el as? JsonObject ?: continue
                val num = obj["mal_id"]?.jsonPrimitive?.intOrNull ?: continue
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                val titleJp = obj["title_japanese"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                val aired = obj["aired"]?.jsonPrimitive?.contentOrNull?.take(10)?.takeIf { it.isNotBlank() }
                val filler = obj["filler"]?.jsonPrimitive?.booleanOrNull == true
                val recap = obj["recap"]?.jsonPrimitive?.booleanOrNull == true
                val score = obj["score"]?.jsonPrimitive?.doubleOrNull
                map[num] = EpisodeGuideEntry(
                    episodeNumber = num,
                    title = title,
                    titleJapanese = titleJp,
                    airedDate = aired,
                    isFiller = filler,
                    isRecap = recap,
                    score = score
                )
            }
            JikanEpisodeGuidePage(entries = map, hasNextPage = hasNext)
        }.getOrDefault(JikanEpisodeGuidePage(emptyMap(), false))
    }
}
