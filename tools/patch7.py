import re, sys, glob

path = glob.glob("src/all/tooniboy/src/**/Tooniboy.kt", recursive=True)
path = path[0] if path else sys.argv[1]
src = open(path, encoding="utf-8").read()

if "fun blakiteVideos(" in src:
    sys.exit("Already patched.")

pat = re.compile(r'(\s*)"vidmoly" in src -> vidmolyVideos\(src\)')
m = pat.search(src)
if not m:
    sys.exit("Could not find the vidmoly routing line; paste me the 'when' block.")
src = src[:m.end()] + m.group(1) + '"blakiteapi" in src -> blakiteVideos(src)' + src[m.end():]

fn = r'''    private fun blakiteVideos(url: String): List<Video> {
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

'''
i = src.find("override fun videoListSelector()")
if i == -1:
    sys.exit("Could not find videoListSelector.")
i = src.rfind("\n", 0, i) + 1
src = src[:i] + fn + src[i:]
open(path, "w", encoding="utf-8").write(src)
print("Patched", path)
