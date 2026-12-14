import re, sys, glob

path = glob.glob("src/all/tooniboy/src/**/Tooniboy.kt", recursive=True)
path = path[0] if path else sys.argv[1]
src = open(path, encoding="utf-8").read()

if "fun isSupported(" in src:
    sys.exit("Already patched.")

s = src.find("override fun videoListParse(")
e = src.find("private val playlistUtils")
if s == -1 or e == -1 or e < s:
    sys.exit("Could not find the function boundaries; paste me the Videos section.")
s = src.rfind("\n", 0, s) + 1
e = src.rfind("\n", 0, e) + 1

new_fn = r'''    override fun videoListParse(response: Response): List<Video> {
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

'''
src = src[:s] + new_fn + src[e:]

old = "override val client = network.cloudflareClient"
if old in src and "connectTimeout" not in src:
    src = src.replace(
        old,
        old + "\n        .newBuilder()\n"
              "        .connectTimeout(8, java.util.concurrent.TimeUnit.SECONDS)\n"
              "        .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)\n"
              "        .build()", 1)
elif "connectTimeout" not in src:
    print("NOTE: could not add client timeouts (client line not found)")

open(path, "w", encoding="utf-8").write(src)
print("Patched", path)
