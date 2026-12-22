package com.aniflow.core.common.anime

import com.aniflow.core.common.torrent.RemoteServerType
import com.aniflow.core.common.torrent.RemoteTorrentStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalEcosystemV9Test {

    @Test
    fun `animetosho parser extracts mirrors and subtitle attachments`() {
        val raw = """
            [
              {
                "id": 999123,
                "title": "[SubsPlease] Frieren - 01 (1080p)",
                "link": "https://animetosho.org/view/subsplease-frieren-01.n999123",
                "info_hash": "abcdef0123456789abcdef0123456789abcdef01",
                "nyaa_id": 1900001,
                "torrent_url": "https://animetosho.org/storage/torrents/abc.torrent",
                "magnet_uri": "magnet:?xt=urn:btih:abcdef0123456789abcdef0123456789abcdef01",
                "total_size": 1400000000,
                "seeders": 120,
                "leechers": 15,
                "attachment_url": "https://storage.animetosho.org/attach/subs.7z"
              }
            ]
        """.trimIndent()
        val entries = AnimeToshoJsonParser.parseEntries(raw)
        assertEquals(1, entries.size)
        val e = entries.first()
        assertEquals(999123L, e.id)
        assertEquals(1900001L, e.nyaaId)
        assertEquals(1, e.subtitleAttachments.size)
        assertTrue(e.subtitleAttachments.first().url.endsWith("subs.7z"))
        assertTrue(AnimeToshoJsonParser.parseEntries("bad").isEmpty())
    }

    @Test
    fun `trace moe parser sorts by similarity filters adult and formats timestamp`() {
        val raw = """
            {
              "result": [
                {
                  "anilist": {"id": 100, "idMal": 200, "title": {"romaji": "Adult Show"}, "isAdult": true},
                  "episode": 1, "from": 10.0, "to": 12.0, "similarity": 0.99
                },
                {
                  "anilist": {"id": 154587, "idMal": 52991, "title": {"english": "Frieren", "romaji": "Sousou no Frieren"}, "isAdult": false},
                  "episode": 5, "from": 125.4, "to": 128.0, "similarity": 0.96, "image": "https://example.com/1.jpg"
                },
                {
                  "anilist": {"id": 21, "idMal": 21, "title": {"romaji": "One Piece"}, "isAdult": false},
                  "episode": 1000, "from": 60.0, "to": 63.0, "similarity": 0.85
                }
              ]
            }
        """.trimIndent()
        val matches = TraceMoeJsonParser.parseMatches(raw)
        assertEquals(2, matches.size)
        assertEquals("Frieren", matches[0].displayTitle)
        assertEquals("02:05", matches[0].formattedTimestamp)
        assertEquals(21, matches[1].anilistId)
    }

    @Test
    fun `omnibox parser recognizes uploader anilist and mal shortcuts`() {
        val up = SearchOmniboxParser.parse("@SubsPlease")
        assertTrue(up is SearchOmniboxCommand.FilterUploader && up.uploader == "SubsPlease")
        val up2 = SearchOmniboxParser.parse("user:Erai-raws")
        assertTrue(up2 is SearchOmniboxCommand.FilterUploader && up2.uploader == "Erai-raws")
        val al = SearchOmniboxParser.parse("al:154587")
        assertTrue(al is SearchOmniboxCommand.JumpAniListId && al.anilistId == 154587)
        val mal = SearchOmniboxParser.parse("MAL:52991")
        assertTrue(mal is SearchOmniboxCommand.JumpMalId && mal.malId == 52991)
        val genre1 = SearchOmniboxParser.parse("#action")
        assertTrue(genre1 is SearchOmniboxCommand.FilterGenre && genre1.genre == "Action")
        val genre2 = SearchOmniboxParser.parse("#sci-fi")
        assertTrue(genre2 is SearchOmniboxCommand.FilterGenre && genre2.genre == "Sci-Fi")
        val genre3 = SearchOmniboxParser.parse("#slice_of_life")
        assertTrue(genre3 is SearchOmniboxCommand.FilterGenre && genre3.genre == "Slice Of Life")
        assertNull(SearchOmniboxParser.parse("Frieren 1080p"))
    }

    @Test
    fun `canonical filename formatter sanitizes and pads season and episode`() {
        assertEquals(
            "Sousou no Frieren - S01E05.mkv",
            CanonicalAnimeFilenameFormatter.formatCanonicalName("Sousou no Frieren", 1, 5, "mkv")
        )
        assertEquals(
            "Re Zero - S02E12.mp4",
            CanonicalAnimeFilenameFormatter.formatCanonicalName("Re:Zero", 2, 12, ".MP4")
        )
        assertEquals(
            "Akira.mkv",
            CanonicalAnimeFilenameFormatter.formatCanonicalName("Akira", null, null, "mkv")
        )
    }

    @Test
    fun `subtitle time shifter shifts srt and vtt and clamps at zero`() {
        val srt = "1\n00:00:01,500 --> 00:00:04,000\nHello\n"
        val shiftedPlus = SubtitleTimeShifter.shiftSubtitles(srt, 1200L)
        assertTrue(shiftedPlus.contains("00:00:02,700 --> 00:00:05,200"))

        val shiftedNeg = SubtitleTimeShifter.shiftSubtitles(srt, -3000L)
        assertTrue(shiftedNeg.contains("00:00:00,000 --> 00:00:01,000"))

        val vtt = "WEBVTT\n\n00:10.500 --> 00:12.000\nLine\n"
        val vttShifted = SubtitleTimeShifter.shiftSubtitles(vtt, 500L)
        assertTrue(vttShifted.contains("00:11.000 --> 00:12.500"))
    }

    @Test
    fun `transmission json parser maps torrent-get fields accurately`() {
        val raw = """
            {
              "result": "success",
              "arguments": {
                "torrents": [
                  {
                    "hashString": "abc123",
                    "name": "Frieren S01",
                    "totalSize": 1000,
                    "leftUntilDone": 250,
                    "percentDone": 0.75,
                    "rateDownload": 50,
                    "rateUpload": 10,
                    "status": 4,
                    "peersSendingToUs": 8,
                    "peersGettingFromUs": 2,
                    "uploadRatio": 0.4,
                    "downloadDir": "/downloads/anime"
                  }
                ]
              }
            }
        """.trimIndent()
        val list = TransmissionJsonParser.parseTorrents(raw)
        assertEquals(1, list.size)
        val t = list.first()
        assertEquals(RemoteServerType.TRANSMISSION, t.serverType)
        assertEquals(RemoteTorrentStatus.DOWNLOADING, t.status)
        assertEquals(750L, t.downloadedBytes)
        assertEquals(5L, t.etaSeconds)
    }
}
