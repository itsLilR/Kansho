package dev.lilrajoo.kansho.browser

// KANSHO -->
/**
 * Rewrites an HLS video made of fMP4 pieces into mpv's own list of pieces (EDL). The HLS reader inside the player
 * reads garbage after a jump in such a stream and never recovers; with a list, mpv opens the right piece itself.
 */
object PiecedHls {
    private val ATTRIBUTE = Regex("""([A-Z0-9-]+)=("[^"]*"|[^,]*)""")

    private data class Sound(val group: String, val name: String, val lang: String, val default: Boolean, val url: String)

    /**
     * [fetch] returns a playlist's text, or null. [bitrate] picks the best quality up to it, the sharpest without it.
     * Null when this isn't a finished, unencrypted fMP4 stream: the player then takes the address as it is.
     * [keepSubtitles] also gives null for a stream with subtitle tracks of its own, which the list would leave out.
     * [baseOf] is where a fetched playlist really came from (after redirects), for the addresses inside it.
     */
    fun build(
        url: String,
        bitrate: Long? = null,
        keepSubtitles: Boolean = false,
        baseOf: (String) -> String = { it },
        fetch: (String) -> String?,
    ): String? {
        val text = fetch(url) ?: return null
        val base = baseOf(url)
        if ("#EXT-X-STREAM-INF" !in text) return pieces(text, base)?.let { "edl://$it" }
        if (keepSubtitles && "TYPE=SUBTITLES" in text) return null

        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val variants = lines.indices.filter { lines[it].startsWith("#EXT-X-STREAM-INF") }.mapNotNull { i ->
            val address = lines.drop(i + 1).firstOrNull { !it.startsWith("#") }?.let { absolute(base, it) }
            address?.let { attributes(lines[i]) to it }
        }
        fun bandwidth(v: Pair<Map<String, String>, String>) = v.first["BANDWIDTH"]?.toLongOrNull() ?: 0L
        val variant = variants.filter { bitrate == null || bandwidth(it) <= bitrate }.maxByOrNull(::bandwidth)
            ?: variants.minByOrNull(::bandwidth)
            ?: return null
        val video = fetch(variant.second)?.let { pieces(it, baseOf(variant.second)) } ?: return null

        val sounds = lines.filter { it.startsWith("#EXT-X-MEDIA:") }.map(::attributes)
            .filter { it["TYPE"] == "AUDIO" && it["GROUP-ID"] == variant.first["AUDIO"] }
            .mapNotNull { a ->
                val address = a["URI"]?.let { absolute(base, it) } ?: return@mapNotNull null
                Sound(a["GROUP-ID"].orEmpty(), a["NAME"].orEmpty(), a["LANGUAGE"].orEmpty(), a["DEFAULT"] == "YES", address)
            }
            .sortedByDescending { it.default }
        val audio = sounds.map { s ->
            val list = fetch(s.url)?.let { pieces(it, baseOf(s.url)) } ?: return null
            val meta = listOfNotNull(
                s.lang.takeIf { it.isNotEmpty() }?.let { "lang=" + quoted(it) },
                s.name.takeIf { it.isNotEmpty() }?.let { "title=" + quoted(it) },
            )
            (listOf("!new_stream") + (if (meta.isEmpty()) emptyList() else listOf("!track_meta," + meta.joinToString(","))) + list)
                .joinToString(";")
        }
        return "edl://" + (listOf(video) + audio).joinToString(";")
    }

    /** One playlist's pieces, or null when the player has to read this playlist itself. */
    private fun pieces(text: String, base: String): String? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val unsupported = lines.any {
            it.startsWith("#EXT-X-BYTERANGE") || it.startsWith("#EXT-X-DISCONTINUITY") ||
                (it.startsWith("#EXT-X-KEY") && "METHOD=NONE" !in it)
        }
        if (unsupported || "#EXT-X-ENDLIST" !in lines) return null

        val start = lines.filter { it.startsWith("#EXT-X-MAP:") }.map(::attributes).distinct().singleOrNull() ?: return null
        if ("BYTERANGE" in start) return null
        val init = start["URI"]?.let { absolute(base, it) } ?: return null

        val out = mutableListOf("!mp4_dash,init=" + quoted(init))
        var length: String? = null
        for (line in lines) {
            if (line.startsWith("#EXTINF:")) {
                length = line.substringAfter(':').substringBefore(',').trim()
            } else if (!line.startsWith("#")) {
                val piece = absolute(base, line) ?: return null
                out += quoted(piece) + ",length=" + (length?.toDoubleOrNull() ?: return null)
                length = null
            }
        }
        return out.takeIf { it.size > 1 }?.joinToString(";")
    }

    /** EDL's escaping, so that commas and semicolons in a value are only text. */
    private fun quoted(value: String) = "%${value.toByteArray().size}%$value"

    private fun attributes(line: String) = ATTRIBUTE.findAll(line.substringAfter(':'))
        .associate { it.groupValues[1] to it.groupValues[2].trim('"') }

    private fun absolute(base: String, address: String) = runCatching { java.net.URI(base).resolve(address).toString() }.getOrNull()
}
// <-- KANSHO
