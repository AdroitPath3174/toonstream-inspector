
package eu.kanade.tachiyomi.animeextension.all.tooniboy

import eu.kanade.tachiyomi.animesource.AnimeHttpSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import okhttp3.Request
import okhttp3.Response
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

class Tooniboy : AnimeHttpSource() {

    override val name = "Tooniboy"
    override val baseUrl = "https://tooniboy.xyz"
    override val lang = "all"
    override val supportsLatest = false

    override fun popularAnimeRequest(page: Int): Request {
        return GET("$baseUrl/series", headers)
    }

    override fun popularAnimeParse(response: Response): AnimesPage {
        val document = response.asJsoup()
        val animeList = parseAnimeList(document)
        return AnimesPage(animeList, false)
    }

    override fun latestUpdatesRequest(page: Int): Request {
        return popularAnimeRequest(page)
    }

    override fun latestUpdatesParse(response: Response): AnimesPage {
        return popularAnimeParse(response)
    }

    override fun searchAnimeRequest(
        page: Int,
        query: String,
        filters: AnimeFilterList,
    ): Request {
        return GET("$baseUrl/?s=${query.replace(" ", "+")}", headers)
    }

    override fun searchAnimeParse(response: Response): AnimesPage {
        val document = response.asJsoup()
        val animeList = parseAnimeList(document)
        return AnimesPage(animeList, false)
    }

    private fun parseAnimeList(document: Document): List<SAnime> {
        return document.select("a[href*=/series/]").mapNotNull { element ->
            val url = element.absUrl("href")
            if (url.isBlank()) return@mapNotNull null

            val anime = SAnime.create()
            anime.url = url
            anime.title = element.selectFirst("img")?.attr("alt")
                ?.takeIf { it.isNotBlank() }
                ?: element.text().trim()

            anime.thumbnail_url = element.selectFirst("img")?.absUrl("src")

            anime
        }.distinctBy { it.url }
    }

    override fun animeDetailsRequest(anime: SAnime): Request {
        return GET(anime.url, headers)
    }

    override fun animeDetailsParse(response: Response): SAnime {
        val document = response.asJsoup()
        val anime = SAnime.create()

        anime.url = response.request.url.toString()
        anime.title = document.selectFirst("h1")?.text()?.trim()
            ?: document.title()

        anime.thumbnail_url = document.selectFirst("img[alt*=Image]")?.absUrl("src")

        anime.description = document.selectFirst(".description")?.text()?.trim()

        anime.status = SAnime.UNKNOWN

        return anime
    }

    override fun episodeListRequest(anime: SAnime): Request {
        return GET("${anime.url.trimEnd('/')}/season/1", headers)
    }

    override fun episodeListParse(response: Response): List<SEpisode> {
        val document = response.asJsoup()

        return document.select("li article.episodes").mapNotNull { article ->
            val link = article.selectFirst("a.lnk-blk")
                ?: article.selectFirst("a[href*=/episode/]")
                ?: return@mapNotNull null

            val episode = SEpisode.create()
            episode.url = link.absUrl("href")

            episode.name = article.selectFirst(".entry-title1")?.text()?.trim()
                ?: article.selectFirst(".num-epi")?.text()?.trim()
                ?: link.text().trim()

            val numberText = article.selectFirst(".num-epi")?.text()?.trim()
                ?: episode.name

            episode.episode_number =
                Regex("""(\d+)x(\d+)""")
                    .find(numberText)
                    ?.groupValues
                    ?.get(2)
                    ?.toFloatOrNull()
                    ?: 0f

            episode
        }.reversed()
    }

    override fun videoListRequest(episode: SEpisode): Request {
        return GET(episode.url, headers)
    }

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
                videoUrl.isNotBlank() &&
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
