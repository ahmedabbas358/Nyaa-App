package com.aniflow.provider.nyaa

import com.aniflow.provider.nyaa.parser.NyaaHtmlDetailsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.InputStreamReader

/**
 * Unit tests verifying parsing of release details view pages (Section 38, 122).
 */
class NyaaHtmlDetailsParserTest {

    private lateinit var parser: NyaaHtmlDetailsParser

    @Before
    fun setUp() {
        parser = NyaaHtmlDetailsParser()
    }

    private fun loadFixture(path: String): String {
        val stream = javaClass.classLoader?.getResourceAsStream(path)
            ?: throw IllegalArgumentException("Fixture not found: $path")
        return InputStreamReader(stream).readText()
    }

    @Test
    fun testParseDetailsPage() {
        val html = loadFixture("fixtures/nyaa_details_page.html")
        val details = parser.parse(html, releaseId = "1800001")

        assertEquals("1800001", details.id)
        assertEquals("[SubsPlease] Sousou no Frieren - 28 (1080p) [ABCD1234].mkv", details.title)
        assertEquals("SubsPlease", details.uploaderName)
        assertEquals("https://nyaa.si/user/SubsPlease", details.uploaderUrl)
        assertEquals(142, details.seeders)
        assertEquals(4, details.leechers)
        assertEquals(3520L, details.completedDownloads)
        assertEquals("0123456789abcdef0123456789abcdef01234567", details.infoHash)
        assertEquals("1.4 GiB", details.sizeDisplay)
        assertEquals("https://nyaa.si/download/1800001.torrent", details.torrentUrl)
        assertNotNull(details.magnetUri)
        assertTrue(details.descriptionMarkdown?.contains("Frieren: Beyond Journey's End") == true)
        assertEquals(2, details.commentsCount)
    }

    @Test
    fun testParseSharedFileSizeCompletedRowTrustAndFileTree() {
        val html = """
            <div class="panel panel-success">
              <div class="panel-heading">
                <h3 class="panel-title">[SubsPlease] Dandadan - 01 (1080p) [AA11BB22].mkv</h3>
              </div>
              <div class="panel-body">
                <div class="row">
                  <div class="col-md-1">Category:</div>
                  <div class="col-md-5"><a href="/?c=1_2">Anime - English-translated</a></div>
                  <div class="col-md-1">Date:</div>
                  <div class="col-md-5" data-timestamp="1728000000">2024-10-04 00:00 UTC</div>
                </div>
                <div class="row">
                  <div class="col-md-1">Submitter:</div>
                  <div class="col-md-5"><a href="/user/SubsPlease">SubsPlease</a></div>
                  <div class="col-md-1">Seeders:</div>
                  <div class="col-md-5">850</div>
                </div>
                <div class="row">
                  <div class="col-md-1">Information:</div>
                  <div class="col-md-5"><a href="https://subsplease.org/">subsplease.org</a></div>
                  <div class="col-md-1">Leechers:</div>
                  <div class="col-md-5">35</div>
                </div>
                <div class="row">
                  <div class="col-md-1">File size:</div>
                  <div class="col-md-5">1.9 GiB</div>
                  <div class="col-md-1">Completed:</div>
                  <div class="col-md-5">41200</div>
                </div>
                <div class="row">
                  <div class="col-md-1">Info hash:</div>
                  <div class="col-md-5"><kbd>deadbeefdeadbeefdeadbeefdeadbeefdeadbeef</kbd></div>
                </div>
              </div>
              <div class="panel-footer clearfix">
                <a href="/download/2198551.torrent">Download Torrent</a>
                <a href="magnet:?xt=urn:btih:deadbeefdeadbeefdeadbeefdeadbeefdeadbeef">Magnet</a>
              </div>
            </div>
            <div class="torrent-file-list">
              <ul>
                <li><a href="#" class="folder">Dandadan S01</a>
                  <ul>
                    <li>Episode 01.mkv <span class="file-size">(1.9 GiB)</span></li>
                  </ul>
                </li>
              </ul>
            </div>
            <div id="comments" class="panel panel-default">
              <div class="panel-heading"><h3 class="panel-title">Comments - 1</h3></div>
              <div class="comment-panel">
                <p><a href="/user/Reviewer">Reviewer</a> <small>2024-10-04</small></p>
                <div class="comment-content">Clean encode!</div>
              </div>
            </div>
        """.trimIndent()

        val details = parser.parse(html, releaseId = "2198551")
        assertTrue(details.isTrusted)
        assertFalse(details.isRemake)
        assertEquals("1.9 GiB", details.sizeDisplay)
        assertEquals(41200L, details.completedDownloads)
        assertEquals("https://subsplease.org/", details.informationUrl)
        assertEquals(1, details.files.size)
        assertEquals("Dandadan S01/Episode 01.mkv", details.files[0].path)
        assertEquals("1.9 GiB", details.files[0].sizeDisplay)
        assertEquals(1, details.commentsCount)
        assertEquals("Clean encode!", details.comments.first().text)
    }
}
