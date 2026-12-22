package com.aniflow.core.common.torrent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteTorrentAndMatcherTest {

    @Test
    fun parseQbittorrentTorrentsAndFiles_extractsAccurateFields() {
        val torrentsJson = """
            [
              {
                "hash": "abcdef1234567890",
                "name": "[SubsPlease] Frieren - 01 (1080p)",
                "size": 1450000000,
                "progress": 0.65,
                "dlspeed": 5242880,
                "upspeed": 102400,
                "num_seeds": 42,
                "num_leechs": 5,
                "eta": 95,
                "state": "downloading",
                "category": "Anime",
                "save_path": "/downloads/anime",
                "seq_dl": true,
                "f_l_piece_prio": true
              }
            ]
        """.trimIndent()
        val parsed = RemoteTorrentJsonParser.parseQbittorrentTorrents(torrentsJson)
        assertEquals(1, parsed.size)
        val item = parsed.first()
        assertEquals(RemoteServerType.QBITTORRENT, item.serverType)
        assertEquals("abcdef1234567890", item.id)
        assertEquals(RemoteTorrentStatus.DOWNLOADING, item.status)
        assertEquals(0.65f, item.progress, 0.001f)
        assertEquals(5242880L, item.downloadSpeedBps)
        assertEquals(42, item.seeders)
        assertEquals("Anime", item.category)
        assertTrue(item.isSequential)

        val filesJson = """
            [
              {"index": 0, "name": "Frieren/01.mkv", "size": 700000000, "progress": 1.0, "priority": 7},
              {"index": 1, "name": "Frieren/NCOP.mkv", "size": 100000000, "progress": 0.0, "priority": 0}
            ]
        """.trimIndent()
        val files = RemoteTorrentJsonParser.parseQbittorrentFiles(filesJson)
        assertEquals(2, files.size)
        assertEquals(RemoteFilePriority.MAXIMAL, files[0].priority)
        assertEquals(RemoteFilePriority.SKIP, files[1].priority)
        assertEquals("Frieren/01.mkv", files[0].path)
    }

    @Test
    fun parseAria2StatusAndFiles_handlesActiveAndCompleteTasks() {
        val aria2Json = """
            [
              {
                "gid": "2089b05ecca3d829",
                "status": "active",
                "totalLength": "1000000",
                "completedLength": "250000",
                "downloadSpeed": "50000",
                "uploadSpeed": "1000",
                "connections": "12",
                "numSeeders": "8",
                "dir": "/data/anime",
                "bittorrent": {"info": {"name": "Dandadan S01 Batch"}}
              },
              {
                "gid": "completed001",
                "status": "complete",
                "totalLength": "500",
                "completedLength": "500",
                "downloadSpeed": "0",
                "uploadSpeed": "0",
                "files": [{"index": "1", "path": "/data/anime/Dandadan - 02.mkv", "length": "500", "completedLength": "500", "selected": "true"}]
              }
            ]
        """.trimIndent()
        val tasks = RemoteTorrentJsonParser.parseAria2StatusArray(aria2Json)
        assertEquals(2, tasks.size)
        assertEquals("Dandadan S01 Batch", tasks[0].name)
        assertEquals(RemoteTorrentStatus.DOWNLOADING, tasks[0].status)
        assertEquals(0.25f, tasks[0].progress, 0.001f)
        assertEquals(RemoteTorrentStatus.COMPLETED, tasks[1].status)
        assertEquals(1.0f, tasks[1].progress, 0.001f)
    }

    @Test
    fun parseTorrServeFilesAndBuildUrls_producesEncodedPlayableStreamUrls() {
        val statJson = """
            {
              "file_stats": [
                {"id": 1, "path": "Show/Show - 01.mkv", "length": 800000000},
                {"id": 2, "path": "Show/Show - 02.mkv", "length": 790000000}
              ]
            }
        """.trimIndent()
        val files = RemoteTorrentJsonParser.parseTorrServeFiles(statJson)
        assertEquals(2, files.size)
        assertEquals(1, files[0].id)
        assertEquals("Show - 01.mkv", files[0].fileName)

        assertEquals(
            "http://192.168.1.10:8090/echo",
            TorrServeUrlBuilder.buildEchoUrl("192.168.1.10:8090/")
        )
        val streamUrl = TorrServeUrlBuilder.buildStreamUrl(
            baseUrl = "http://192.168.1.10:8090",
            link = "magnet:?xt=urn:btih:ABCDEF1234567890",
            fileIndex1Based = 2,
            fileName = "Show - 02.mkv",
            title = "Show"
        )
        assertTrue(streamUrl.startsWith("http://192.168.1.10:8090/stream/"))
        assertTrue(streamUrl.contains("index=2"))
        assertTrue(streamUrl.contains("&play"))
        assertTrue(streamUrl.contains("link=magnet"))

        val mediaUrl = TorrServeUrlBuilder.buildHttpMediaUrl(
            "http://192.168.1.10:8080/downloads/",
            "Anime Folder/Ep 01.mkv"
        )
        assertEquals("http://192.168.1.10:8080/downloads/Anime%20Folder/Ep%2001.mkv", mediaUrl)
        assertNull(TorrServeUrlBuilder.buildHttpMediaUrl("", "file.mkv"))
    }

    @Test
    fun filenameMatcher_parsesFansubFormatsWithoutResolutionOrYearFalsePositives() {
        val fansub = TorrentFileEpisodeMatcher.parseFilename(
            "[SubsPlease] Sousou no Frieren - 12 (1080p) [ABCDEF12].mkv"
        )
        assertTrue(fansub.isVideo)
        assertFalse(fansub.isBatch)
        assertEquals(12, fansub.episodeNumber)
        assertEquals("1080p", fansub.resolution)

        val sxxexx = TorrentFileEpisodeMatcher.parseFilename(
            "Attack.on.Titan.S04E28.2023.2160p.HEVC.x265.10bit.mkv"
        )
        assertEquals(4, sxxexx.seasonNumber)
        assertEquals(28, sxxexx.episodeNumber)

        val batch = TorrentFileEpisodeMatcher.parseFilename(
            "[Judas] Jujutsu Kaisen - S02 (01-23) [1080p][HEVC x265 10bit].mkv"
        )
        assertTrue(batch.isBatch)
        assertNull(batch.episodeNumber)

        val noEpMovie = TorrentFileEpisodeMatcher.parseFilename(
            "Suzume no Tojimari (2022) [1080p] [x265].mkv"
        )
        assertNull(noEpMovie.episodeNumber)
        assertEquals("1080p", noEpMovie.resolution)

        assertTrue(
            TorrentFileEpisodeMatcher.matchesAnimeAndEpisode(
                "[SubsPlease] Frieren Beyond Journey's End - 05 (1080p).mkv",
                listOf("Frieren: Beyond Journey's End", "Sousou no Frieren"),
                targetEpisode = 5
            )
        )
        assertFalse(
            TorrentFileEpisodeMatcher.matchesAnimeAndEpisode(
                "[SubsPlease] Frieren Beyond Journey's End - 05 (1080p).mkv",
                listOf("Frieren: Beyond Journey's End"),
                targetEpisode = 6
            )
        )
    }

    @Test
    fun subtitleMatcher_prefersExactStemThenEpisodeNumberInSameDir() {
        val video = "/sdcard/Downloads/Anime/Frieren - 01.mkv"
        val exact = "/sdcard/Downloads/Anime/Frieren - 01.ar.srt"
        val epOnly = "/sdcard/Downloads/Anime/Ep01_sub.vtt"
        val otherDir = "/sdcard/Downloads/Other/Frieren - 01.srt"

        assertEquals(
            exact,
            TorrentFileEpisodeMatcher.findMatchingSubtitlePath(video, listOf(otherDir, epOnly, exact))
        )
        assertEquals(
            epOnly,
            TorrentFileEpisodeMatcher.findMatchingSubtitlePath(video, listOf(otherDir, epOnly))
        )
        assertNotNull(
            TorrentFileEpisodeMatcher.findMatchingSubtitlePath(video, listOf(exact))
        )
    }
}
