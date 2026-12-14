package eu.kanade.tachiyomi.animeextension.all.tooniboy

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.ParsedAnimeHttpSource
import eu.kanade.tachiyomi.lib.playlistutils.PlaylistUtils
import eu.kanade.tachiyomi.lib.voeextractor.VoeExtractor
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.util.asJsoup
import okhttp3.Headers
import okhttp3.Request
import okhttp3.Response
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

class Tooniboy : ParsedAnimeHttpSource() {

    override val name = "Tooniboy"
    override val baseUrl = "https://tooniboy.xyz"
    override val lang = "all"
    override val client = network.cloudflareClient
        .newBuilder()
        .connectTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .build()
    override val supportsLatest = true

    override fun headersBuilder(): Headers.Builder = super.headersBuilder()
        .add("Referer", "$baseUrl/")

    // ============================== Listing ===============================
    private val cardSelector = "article.post:has(a.lnk-blk)"
    private val nextSelector = "div.nav-links a:contains(NEXT)"

    private fun cardToAnime(element: Element): SAnime = SAnime.create().apply {
        setUrlWithoutDomain(element.selectFirst("a.lnk-blk")!!.attr("href"))
        title = element.selectFirst("h2.entry-title")?.text()?.trim().orEmpty()
        thumbnail_url = element.selectFirst("img")?.attr("abs:src")?.replace("w780//", "w780/")
    }

    // Popular = anime category
    override fun popularAnimeRequest(page: Int): Request =
        GET("$baseUrl/category/anime?type=all&page=$page", headers)
    override fun popularAnimeSelector() = cardSelector
    override fun popularAnimeFromElement(element: Element) = cardToAnime(element)
    override fun popularAnimeNextPageSelector() = nextSelector

    // Latest = cartoon category
    override fun latestUpdatesRequest(page: Int): Request =
        GET("$baseUrl/category/cartoon?type=all&page=$page", headers)
    override fun latestUpdatesSelector() = cardSelector
    override fun latestUpdatesFromElement(element: Element) = cardToAnime(element)
    override fun latestUpdatesNextPageSelector() = nextSelector

    // ============================== Search ================================
    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request =
        GET("$baseUrl/s?q=${java.net.URLEncoder.encode(query, "UTF-8")}&page=$page", headers)
    override fun searchAnimeSelector() = cardSelector
    override fun searchAnimeFromElement(element: Element) = cardToAnime(element)
    override fun searchAnimeNextPageSelector() = nextSelector

    // ============================== Details ===============================
    override fun animeDetailsParse(document: Document): SAnime = SAnime.create().apply {
        title = document.selectFirst("h1.entry-title")?.text()?.trim().orEmpty()
        thumbnail_url = document.selectFirst("figure img")?.attr("abs:src")
        description = document.selectFirst("div.description p")?.text()
        genre = document.select("span.genres a[href^=/category/]")
            .joinToString { it.text().trim() }
        status = SAnime.UNKNOWN
    }

    // ============================== Episodes ==============================
    override fun episodeListSelector() = "article.episodes"

    override fun episodeFromElement(element: Element): SEpisode = SEpisode.create().apply {
        setUrlWithoutDomain(element.selectFirst("a.lnk-blk")!!.attr("href"))
        val num = element.selectFirst("span.num-epi")?.text()?.trim().orEmpty() // e.g. "1x12"
        val parts = num.split("x")
        val season = parts.getOrNull(0)?.toIntOrNull() ?: 1
        val ep = parts.getOrNull(1)?.toFloatOrNull() ?: 0F
        name = "Season $season - Episode ${ep.toInt()}"
        episode_number = season * 1000 + ep
    }

    override fun episodeListParse(response: Response): List<SEpisode> {
        val path = response.request.url.encodedPath
        val document = response.asJsoup()

        // Movies have no episode list: one playable entry pointing at the movie page
        if (path.startsWith("/movies/")) {
            return listOf(
                SEpisode.create().apply {
                    setUrlWithoutDomain(response.request.url.toString())
                    name = "Movie"
                    episode_number = 1F
                },
            )
        }

        val seasonUrls = document.select("a.season-btn[data-url]").map { it.attr("data-url") }
        val episodes = if (seasonUrls.isEmpty()) {
            document.select(episodeListSelector()).map(::episodeFromElement)
        } else {
            seasonUrls.flatMap { url ->
                client.newCall(GET(baseUrl + url, headers)).execute()
                    .asJsoup()
                    .select(episodeListSelector())
                    .map(::episodeFromElement)
            }
        }
        episodes.forEachIndexed { i, ep -> ep.episode_number = (i + 1).toFloat() }
        return episodes.sortedByDescending { it.episode_number }
    }

    // ============================== Videos ================================
    override fun videoListParse(response: Response): List<Video> {
        val document = response.asJsoup()
        val servers = document.select("div[id^=options-] iframe")
            .map { it.attr("data-src").ifBlank { it.attr("src") } }
            .filter { it.isNotBlank() && isSupported(it) }
        if (servers.isEmpty()) throw Exception("No supported servers on this page")

        val pool = java.util.concurrent.Executors.newFixedThreadPool(servers.size)
        val log = StringBuilder()
        val videos = try {
            val futures = servers.map { src ->
                src to pool.submit(java.util.concurrent.Callable { videosFor(src) })
            }
            futures.flatMap { (src, future) ->
                try {
                    future.get(20, java.util.concurrent.TimeUnit.SECONDS)
                } catch (e: Exception) {
                    val cause = e.cause ?: e
                    log.append("ERR ${hostOf(src)}: ${cause.javaClass.simpleName} ${cause.message?.take(80)}\n")
                    emptyList()
                }
            }
        } finally {
            pool.shutdownNow()
        }
        if (videos.isEmpty()) throw Exception(log.toString().ifBlank { "No videos found" })
        return videos
    }

    private fun hostOf(url: String) = url.substringAfter("//").substringBefore("/").lowercase()

    private fun isSupported(src: String): Boolean {
        val host = hostOf(src)
        return "vidmoly" in host || "blakiteapi" in host || "voe" in host
    }

    private fun videosFor(src: String): List<Video> {
        val host = hostOf(src)
        return when {
            "vidmoly" in host -> vidmolyVideos(src)
            "blakiteapi" in host -> blakiteVideos(src)
            else -> VoeExtractor(client).videosFromUrl(src, "Voe - ")
        }
    }

    private val playlistUtils by lazy { PlaylistUtils(client, headers) }

    private fun vidmolyVideos(url: String): List<Video> {
        val resp = client.newCall(GET(url, headers)).execute()
        val finalUrl = resp.request.url
        val html = resp.use { it.body?.string().orEmpty() }
        val m3u8 = Regex("""sources\s*:\s*\[\s*\{\s*file\s*:\s*['"]([^'"]+)['"]""")
            .find(html)?.groupValues?.get(1)
            ?: throw Exception("no m3u8 in page")
        val referer = "${finalUrl.scheme}://${finalUrl.host}/"
        return playlistUtils.extractFromHls(
            playlistUrl = m3u8,
            referer = referer,
            videoNameGen = { quality -> "Vidmoly - $quality" },
        )
    }

    private fun blakiteVideos(url: String): List<Video> {
        val html = client.newCall(GET(url, headers)).execute().use { it.body?.string().orEmpty() }
        val cfgText = html.substringAfter("window.CFG=", "")
            .substringBefore(";window.DBG")
            .substringBefore("</script>")
            .trim()
            .trimEnd(';')
        if (cfgText.isBlank()) throw Exception("blakite: no CFG")
        val cfg = org.json.JSONObject(cfgText)
        val id = cfg.optString("dataId")
        if (id.isBlank()) throw Exception("blakite: ${cfg.optString("err").ifBlank { "no dataId" }}")
        if (!cfg.optString("format").equals("M3U8", ignoreCase = true)) {
            throw Exception("blakite: format ${cfg.optString("format")} not supported yet")
        }

        val base = "https://hugh.cdn.rumble.cloud/video/"
        val codes = mapOf(240 to "oaa", 360 to "baa", 480 to "caa", 720 to "gaa", 1080 to "haa")
        fun hlsUrl(code: String, range: String): String =
            "$base$id.$code.tar?r_file=chunklist.m3u8&r_type=application%2Fvnd.apple.mpegurl" +
                (if (range.isNotEmpty()) "&r_range=$range" else "")

        val found = linkedMapOf<Int, String>()
        val rangeRegex = Regex("""(\d+-\d+)\s*\(\s*(\d+)\s*p\s*\)""", RegexOption.IGNORE_CASE)
        cfg.optString("ranges").lines().forEach { line ->
            val m = rangeRegex.find(line) ?: return@forEach
            val h = m.groupValues[2].toInt()
            val code = codes[h] ?: return@forEach
            if (h !in found) found[h] = hlsUrl(code, m.groupValues[1])
        }
        if (found.isEmpty()) {
            val order = listOf(240, 360, 480, 720, 1080)
            val n = cfg.optInt("qid", order.size).coerceIn(1, order.size)
            order.take(n).forEach { h -> found[h] = hlsUrl(codes.getValue(h), "") }
        }

        return found.entries.sortedByDescending { it.key }.flatMap { entry ->
            val h = entry.key
            runCatching {
                playlistUtils.extractFromHls(
                    playlistUrl = entry.value,
                    referer = "https://blakiteapi.xyz/",
                    videoNameGen = { _ -> "Blakite - ${h}p" },
                )
            }.getOrDefault(emptyList())
        }
    }

    override fun videoListSelector() = throw UnsupportedOperationException()
    override fun videoFromElement(element: Element) = throw UnsupportedOperationException()
    override fun videoUrlParse(document: Document) = throw UnsupportedOperationException()
}
