
package eu.kanade.tachiyomi.animeextension.all.tooniboy

import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.util.asJsoup
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.net.URLEncoder

class Tooniboy : AnimeHttpSource() {

    override val name = "Tooniboy"
    override val baseUrl = "https://tooniboy.xyz"
    override val lang = "all"
    override val supportsLatest = false

    override fun popularAnimeRequest(page: Int): Request =
        Request.Builder()
            .url("$baseUrl/series")
            .headers(headers)
            .build()

    private fun parseAnimeCards(response: Response): AnimesPage {
        val document = response.asJsoup()

        val animeList = document.select("article.post").mapNotNull { article ->
            val link = article.selectFirst("a.lnk-blk[href]")
                ?: return@mapNotNull null

            val image = article.selectFirst("img[src]")
            val animeUrl = link.absUrl("href")

            if (animeUrl.isBlank()) return@mapNotNull null

            SAnime.create().apply {
                url = animeUrl

                title = article.selectFirst("h2.entry-title")
                    ?.text()
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: image?.attr("alt")
                        ?.trim()
                        ?.takeIf { it.isNotBlank() }
                    ?: "Unknown Anime"

                thumbnail_url = image?.absUrl("src")
                    ?.takeIf { it.isNotBlank() }
            }
        }.distinctBy { it.url }

        return AnimesPage(animeList, false)
    }

    override fun popularAnimeParse(response: Response): AnimesPage =
        parseAnimeCards(response)

    override fun latestUpdatesRequest(page: Int): Request =
        popularAnimeRequest(page)

    override fun latestUpdatesParse(response: Response): AnimesPage =
        popularAnimeParse(response)

    override fun searchAnimeRequest(
        page: Int,
        query: String,
        filters: AnimeFilterList,
    ): Request {
        val encodedQuery = URLEncoder.encode(query, "UTF-8")

        return Request.Builder()
            .url("$baseUrl/search/all?q=$encodedQuery")
            .headers(headers)
            .build()
    }

    override fun searchAnimeParse(response: Response): AnimesPage {
        val json = JSONObject(response.body?.string() ?: "{}")
        val data = json.optJSONArray("data")
            ?: return AnimesPage(emptyList(), false)

        val animeList = mutableListOf<SAnime>()

        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue

            val title = item.optString("title")
            val animePath = item.optString("url")

            if (title.isBlank() || animePath.isBlank()) continue

            val animeUrl = if (animePath.startsWith("http")) {
                animePath
            } else {
                "$baseUrl${if (animePath.startsWith("/")) "" else "/"}$animePath"
            }

            animeList.add(
                SAnime.create().apply {
                    url = animeUrl
                    this.title = title
                },
            )
        }

        return AnimesPage(animeList.distinctBy { it.url }, false)
    }

    override fun animeDetailsRequest(anime: SAnime): Request =
        Request.Builder()
            .url(anime.url)
            .headers(headers)
            .build()

    override fun animeDetailsParse(response: Response): SAnime {
        val document = response.asJsoup()

        return SAnime.create().apply {
            url = response.request.url.toString()

            title = document.selectFirst("h1")
                ?.text()
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: document.title()

            thumbnail_url = document.selectFirst("article.post img[src]")
                ?.absUrl("src")
                ?.takeIf { it.isNotBlank() }
                ?: document.selectFirst("meta[property=og:image]")
                    ?.attr("content")
                    ?.takeIf { it.isNotBlank() }

            description = document.selectFirst(".description")
                ?.text()
                ?.trim()

            status = SAnime.UNKNOWN
        }
    }

    override fun episodeListRequest(anime: SAnime): Request =
        Request.Builder()
            .url("${anime.url.trimEnd('/')}/season/1")
            .headers(headers)
            .build()

    override fun episodeListParse(response: Response): List<SEpisode> {
        val seriesUrl = response.request.url.toString()
            .substringBefore("/season/")

        val seasonUrls = mutableListOf<String>()

        // Discover all seasons from the anime details page.
        try {
            val detailRequest = Request.Builder()
                .url(seriesUrl)
                .headers(headers)
                .build()

            client.newCall(detailRequest).execute().use { detailResponse ->
                if (detailResponse.isSuccessful) {
                    val document = detailResponse.asJsoup()

                    document.select("a.season-btn[data-url]").forEach { button ->
                        val seasonPath = button.attr("data-url").trim()

                        if (seasonPath.isNotBlank()) {
                            val seasonUrl = if (seasonPath.startsWith("http")) {
                                seasonPath
                            } else {
                                "$baseUrl${if (seasonPath.startsWith("/")) "" else "/"}$seasonPath"
                            }

                            seasonUrls.add(seasonUrl)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Fall back to the season URL that Aniyomi requested.
        }

        if (seasonUrls.isEmpty()) {
            seasonUrls.add(response.request.url.toString())
        }

        val allEpisodes = mutableListOf<SEpisode>()

        // Fetch and parse each season separately.
        seasonUrls.distinct().forEach { seasonUrl ->
            try {
                val seasonRequest = Request.Builder()
                    .url(seasonUrl)
                    .headers(headers)
                    .build()

                client.newCall(seasonRequest).execute().use { seasonResponse ->
                    if (seasonResponse.isSuccessful) {
                        val document = seasonResponse.asJsoup()

                        document.select("li article.episodes").forEach { article ->
                            val link = article.selectFirst("a.lnk-blk[href]")
                                ?: article.selectFirst("a[href*=/episode/]")
                                ?: return@forEach

                            val episodeUrl = link.absUrl("href")
                            if (episodeUrl.isBlank()) return@forEach

                            val numberText = article.selectFirst(".num-epi")
                                ?.text()
                                ?.trim()
                                ?: article.selectFirst(".entry-title1")
                                    ?.text()
                                    ?.trim()
                                ?: ""

                            val episodeName = article.selectFirst(".entry-title1")
                                ?.text()
                                ?.trim()
                                ?.takeIf { it.isNotBlank() }
                                ?: numberText
                                    .takeIf { it.isNotBlank() }
                                ?: link.text().trim()

                            val episodeNumber = Regex("""(\d+)x(\d+)""")
                                .find(numberText)
                                ?.groupValues
                                ?.get(2)
                                ?.toFloatOrNull()
                                ?: 0f

                            allEpisodes.add(
                                SEpisode.create().apply {
                                    url = episodeUrl
                                    name = episodeName
                                    episode_number = episodeNumber
                                },
                            )
                        }
                    }
                }
            } catch (_: Exception) {
                // Continue loading other seasons if one fails.
            }
        }

        return allEpisodes.distinctBy { it.url }.reversed()
    }

    override fun videoListRequest(episode: SEpisode): Request =
        Request.Builder()
            .url(episode.url)
            .headers(headers)
            .build()

    override fun videoListParse(response: Response): List<Video> {
        val document = response.asJsoup()
        val videos = mutableListOf<Video>()

        document.select(".aa-tbs-video iframe").forEach { iframe ->
            val videoUrl = iframe.absUrl("src")
                .takeIf { it.isNotBlank() }
                ?: iframe.attr("data-src")

            if (videoUrl.isNotBlank()) {
                videos.add(
                    Video(
                        videoUrl,
                        iframe.attr("title").ifBlank {
                            "Tooniboy Provider"
                        },
                        videoUrl,
                    ),
                )
            }
        }

        document.select(".aa-tbs-video a[href]").forEach { link ->
            val videoUrl = link.absUrl("href")

            if (
                videoUrl.startsWith("http") &&
                videos.none { it.url == videoUrl }
            ) {
                videos.add(
                    Video(
                        videoUrl,
                        link.text().trim().ifBlank { "Provider" },
                        videoUrl,
                    ),
                )
            }
        }

        return videos
    }
}
