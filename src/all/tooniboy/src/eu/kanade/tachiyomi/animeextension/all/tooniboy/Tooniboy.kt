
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

class Tooniboy : AnimeHttpSource() {

    override val name = "Tooniboy"
    override val baseUrl = "https://tooniboy.xyz"
    override val lang = "all"
    override val supportsLatest = false

    override fun popularAnimeRequest(page: Int): Request =
        Request.Builder().url("$baseUrl/series").headers(headers).build()

    override fun popularAnimeParse(response: Response): AnimesPage {
        val document = response.asJsoup()
        val animeList = document.select("a[href*=/series/]").mapNotNull { element ->
            val url = element.absUrl("href")
            if (url.isBlank()) return@mapNotNull null

            SAnime.create().apply {
                this.url = url
                title = element.selectFirst("img")?.attr("alt")
                    ?.takeIf { it.isNotBlank() }
                    ?: element.text().trim()
                thumbnail_url = element.selectFirst("img")?.absUrl("src")
            }
        }.distinctBy { it.url }

        return AnimesPage(animeList, false)
    }

    override fun latestUpdatesRequest(page: Int): Request =
        popularAnimeRequest(page)

    override fun latestUpdatesParse(response: Response): AnimesPage =
        popularAnimeParse(response)

    override fun searchAnimeRequest(
        page: Int,
        query: String,
        filters: AnimeFilterList,
    ): Request =
        Request.Builder().url("$baseUrl/?s=${query.replace(" ", "+")}").headers(headers).build()

    override fun searchAnimeParse(response: Response): AnimesPage =
        popularAnimeParse(response)

    override fun animeDetailsRequest(anime: SAnime): Request =
        Request.Builder().url(anime.url).headers(headers).build()

    override fun animeDetailsParse(response: Response): SAnime {
        val document = response.asJsoup()

        return SAnime.create().apply {
            url = response.request.url.toString()
            title = document.selectFirst("h1")?.text()?.trim()
                ?: document.title()
            thumbnail_url = document.selectFirst("img")?.absUrl("src")
            description = document.selectFirst(".description")?.text()?.trim()
            status = SAnime.UNKNOWN
        }
    }

    override fun episodeListRequest(anime: SAnime): Request =
        Request.Builder().url("${anime.url.trimEnd('/')}/season/1").headers(headers).build()

    override fun episodeListParse(response: Response): List<SEpisode> {
        val document = response.asJsoup()

        return document.select("li article.episodes").mapNotNull { article ->
            val link = article.selectFirst("a.lnk-blk")
                ?: article.selectFirst("a[href*=/episode/]")
                ?: return@mapNotNull null

            val episode = SEpisode.create().apply {
                url = link.absUrl("href")
                name = article.selectFirst(".entry-title1")?.text()?.trim()
                    ?: article.selectFirst(".num-epi")?.text()?.trim()
                    ?: link.text().trim()

                val numberText = article.selectFirst(".num-epi")?.text()?.trim()
                    ?: name

                episode_number = Regex("""(\d+)x(\d+)""")
                    .find(numberText)
                    ?.groupValues
                    ?.get(2)
                    ?.toFloatOrNull()
                    ?: 0f
            }

            episode
        }.reversed()
    }

    override fun videoListRequest(episode: SEpisode): Request =
        Request.Builder().url(episode.url).headers(headers).build()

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
                        iframe.attr("title").ifBlank { "Tooniboy Provider" },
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
