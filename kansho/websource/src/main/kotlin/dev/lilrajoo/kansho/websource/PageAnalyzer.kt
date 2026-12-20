package dev.lilrajoo.kansho.websource

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder

// KANSHO -->
/** Pure functions that read a parsed page. No network, no Android: unit-testable. */
object PageAnalyzer {

    private val json = Json { isLenient = true }

    // ---------- JSON-LD ----------

    /** Every JSON-LD object on the page, with `@graph` members and top-level arrays flattened. */
    fun jsonLd(doc: Document): List<JsonObject> {
        val out = mutableListOf<JsonObject>()
        fun add(e: JsonElement?) {
            when (e) {
                is JsonArray -> e.forEach { add(it) }
                is JsonObject -> {
                    out += e
                    add(e["@graph"])
                }
                else -> Unit
            }
        }
        doc.select("script[type=application/ld+json]").forEach {
            runCatching { add(json.parseToJsonElement(it.data())) }
        }
        return out
    }

    private fun JsonObject.types(): List<String> = when (val t = this["@type"]) {
        is JsonPrimitive -> listOfNotNull(t.contentOrNull)
        is JsonArray -> t.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        else -> emptyList()
    }

    private fun JsonObject.str(key: String): String? = when (val v = this[key]) {
        is JsonPrimitive -> v.contentOrNull
        is JsonObject -> (v["url"] as? JsonPrimitive)?.contentOrNull ?: (v["@id"] as? JsonPrimitive)?.contentOrNull
        is JsonArray -> v.firstNotNullOfOrNull { (it as? JsonPrimitive)?.contentOrNull }
        else -> null
    }

    // ---------- Identity ----------

    fun siteName(doc: Document, host: String): String {
        val candidates = listOfNotNull(
            doc.selectFirst("meta[property=og:site_name]")?.attr("content"),
            jsonLd(doc).firstOrNull { "WebSite" in it.types() }?.str("name"),
            doc.selectFirst("meta[name=application-name]")?.attr("content"),
        )
        candidates.firstOrNull { it.isNotBlank() }?.let { return it.trim() }
        val title = doc.title().split('|', '–', '-', '—', '»', '·').map { it.trim() }.filter { it.isNotEmpty() }
        // Site names are usually the shorter side of "Page | Site".
        title.minByOrNull { it.length }?.takeIf { it.length in 2..30 }?.let { return it }
        return host.removePrefix("www.")
    }

    fun iconUrl(doc: Document): String? {
        val el = doc.select("link[rel~=(?i)apple-touch-icon]").firstOrNull()
            ?: doc.select("link[rel~=(?i)^(shortcut )?icon$]").firstOrNull()
        return el?.absUrl("href")?.takeIf { it.isNotBlank() }
    }

    // ---------- Search ----------

    private val searchParamNames = listOf("q", "s", "search", "query", "keyword", "keywords", "k", "kw", "term", "title", "searchword", "wd")

    /** A search URL template containing `{query}`, from JSON-LD SearchAction or a GET search form. */
    fun searchTemplate(doc: Document): String? {
        for (obj in jsonLd(doc)) {
            val action = obj["potentialAction"] ?: continue
            val actions = if (action is JsonArray) action else JsonArray(listOf(action))
            for (a in actions.filterIsInstance<JsonObject>()) {
                if ("SearchAction" !in a.types()) continue
                val target = a["target"]
                val tpl = when (target) {
                    is JsonPrimitive -> target.contentOrNull
                    is JsonObject -> target.str("urlTemplate")
                    else -> null
                } ?: continue
                return normaliseTemplate(tpl)
            }
        }
        return searchFormTemplate(doc)
    }

    /** Parses an OpenSearch description document; returns the HTML result template. */
    fun openSearchTemplate(xml: String): String? {
        val d = org.jsoup.Jsoup.parse(xml, "", org.jsoup.parser.Parser.xmlParser())
        val url = d.select("Url").firstOrNull { it.attr("type").contains("html") } ?: return null
        val tpl = url.attr("template").takeIf { it.isNotBlank() } ?: return null
        return normaliseTemplate(tpl)
    }

    fun openSearchLink(doc: Document): String? =
        doc.selectFirst("link[rel=search][type=application/opensearchdescription+xml]")?.absUrl("href")
            ?.takeIf { it.isNotBlank() }

    private fun normaliseTemplate(t: String): String =
        t.replace(Regex("\\{(search_term_string|searchTerms|query|q|s|keyword)\\??\\}"), "{query}")
            .replace(Regex("\\{(startPage|page|startIndex)\\??\\}"), "1")
            .replace(Regex("\\{[^}]*\\?\\}"), "")

    private fun searchFormTemplate(doc: Document): String? {
        val forms = doc.select("form").filter { it.attr("method").isBlank() || it.attr("method").equals("get", true) }
        val scored = forms.mapNotNull { form ->
            val input = form.select("input").firstOrNull {
                val type = it.attr("type").lowercase()
                (type == "search" || type == "text" || type.isEmpty()) &&
                    (type == "search" || it.attr("name").lowercase() in searchParamNames)
            } ?: return@mapNotNull null
            val name = input.attr("name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val score = (if (form.attr("role") == "search") 3 else 0) +
                (if (input.attr("type").equals("search", true)) 2 else 0) +
                (if (form.attr("action").contains("search", true)) 2 else 0) +
                (if (name.lowercase() in searchParamNames) 1 else 0)
            Triple(form, input, score) to name
        }.sortedByDescending { it.first.third }
        val (triple, name) = scored.firstOrNull() ?: return null
        val form = triple.first
        val action = form.absUrl("action").ifBlank { doc.location() }
        val extras = form.select("input[type=hidden][name]").joinToString("") {
            "&" + enc(it.attr("name")) + "=" + enc(it.attr("value"))
        }
        val sep = if (action.contains('?')) "&" else "?"
        return "$action$sep${enc(name)}={query}$extras"
    }

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    fun fillTemplate(template: String, query: String): String = template.replace("{query}", enc(query))

    // ---------- Listings ----------

    private fun usableLink(a: Element): Boolean {
        val href = a.attr("href")
        return href.isNotBlank() && !href.startsWith("#") && !href.startsWith("javascript:") &&
            !href.startsWith("mailto:") && !href.startsWith("tel:")
    }

    private fun insideChrome(e: Element): Boolean =
        e.parents().any { it.tagName() in setOf("nav", "header", "footer", "aside") }

    private fun itemKey(e: Element) = e.tagName() + e.classNames().filter { !it.matches(Regex(".*\\d.*")) }.sorted().joinToString("") { ".$it" }

    /** Finds the most card-like repeated structure: ≥4 siblings of the same shape, each with a link, mostly with an image. */
    fun detectListing(doc: Document): ListingSelectors? {
        val body = doc.body()
        var best: Pair<Double, String>? = null
        for (parent in body.getAllElements()) {
            if (insideChrome(parent)) continue
            val groups = parent.children().groupBy { itemKey(it) }
            for ((key, items) in groups) {
                if (items.size < 4) continue
                val withLink = items.filter { it.selectFirst("a[href]")?.let(::usableLink) == true || (it.tagName() == "a" && usableLink(it)) }
                if (withLink.size < items.size * 0.8) continue
                val withImg = withLink.count { it.selectFirst("img") != null }
                val hrefs = withLink.mapNotNull { (if (it.tagName() == "a") it else it.selectFirst("a[href]"))?.attr("href") }.toSet()
                val distinct = hrefs.size.toDouble() / withLink.size
                if (distinct < 0.8) continue
                val avgText = withLink.map { it.text().length }.average()
                if (avgText > 400) continue
                val imgRatio = withImg.toDouble() / withLink.size
                val score = withLink.size * (0.5 + imgRatio * 1.5) * distinct
                if (best == null || score > best.first) {
                    val selector = selectorFor(parent, key, items.size, doc)
                    best = score to selector
                }
            }
        }
        return best?.let { ListingSelectors(it.second) }
    }

    /** A CSS selector that re-selects exactly the repeated items (verified against the document). */
    private fun selectorFor(parent: Element, itemKey: String, expected: Int, doc: Document): String {
        val candidates = listOf(
            cssPath(parent, 4) + " > " + itemKey,
            cssPath(parent, 7) + " > " + itemKey,
            itemKey,
        )
        return candidates.firstOrNull { sel ->
            runCatching { doc.select(sel).size }.getOrDefault(0).let { it in expected..(expected * 2) }
        } ?: candidates.first()
    }

    private fun cssPath(e: Element, depth: Int): String {
        val parts = ArrayDeque<String>()
        var cur: Element? = e
        var n = 0
        while (cur != null && cur.tagName() != "body" && cur.tagName() != "#root" && n < depth) {
            val id = cur.id()
            val seg = when {
                id.isNotBlank() && !id.contains(Regex("\\d{3,}")) && !id.contains(' ') -> "${cur.tagName()}#$id"
                else -> itemKey(cur)
            }
            parts.addFirst(seg)
            if (seg.contains('#')) break
            cur = cur.parent()
            n++
        }
        return parts.joinToString(" > ")
    }

    fun parseListing(doc: Document, selectors: ListingSelectors?): List<Card> {
        val items = selectors?.let { runCatching { doc.select(it.item) }.getOrNull() }?.toList().orEmpty()
        val fromJsonLd = if (items.isEmpty()) jsonLdList(doc) else emptyList()
        if (fromJsonLd.isNotEmpty()) return fromJsonLd
        return items.mapNotNull { cardOf(it) }.distinctBy { it.url }
    }

    private fun jsonLdList(doc: Document): List<Card> {
        val out = mutableListOf<Card>()
        for (obj in jsonLd(doc)) {
            if ("ItemList" !in obj.types()) continue
            val els = obj["itemListElement"] as? JsonArray ?: continue
            for (el in els.filterIsInstance<JsonObject>()) {
                val item = (el["item"] as? JsonObject) ?: el
                val url = item.str("url") ?: continue
                val name = item.str("name") ?: continue
                out += Card(absolute(doc.location(), url), name, item.str("image")?.let { absolute(doc.location(), it) })
            }
        }
        return out
    }

    private fun absolute(base: String, url: String): String =
        runCatching { java.net.URI(base).resolve(url).toString() }.getOrDefault(url)

    fun cardOf(item: Element): Card? {
        val a = (if (item.tagName() == "a" && usableLink(item)) item else null)
            ?: item.select("a[href]").filter(::usableLink).let { links ->
                links.firstOrNull { it.selectFirst("img") != null } ?: links.maxByOrNull { it.text().length } ?: links.firstOrNull()
            } ?: return null
        val img = item.selectFirst("img")
        val title = sequenceOf(
            a.attr("title"),
            item.selectFirst("h1,h2,h3,h4,h5,h6,[class*=title],[class*=name]")?.text().orEmpty(),
            img?.attr("alt").orEmpty(),
            a.text(),
            item.text(),
        ).map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return null
        val thumb = img?.let {
            listOf("data-src", "data-lazy-src", "data-original", "src").map { attr -> it.absUrl(attr) }.firstOrNull { u -> u.isNotBlank() && !u.startsWith("data:") }
        } ?: item.selectFirst("[style*=background-image]")?.attr("style")?.let {
            Regex("url\\(['\"]?([^'\")]+)").find(it)?.groupValues?.get(1)
        }
        return Card(a.absUrl("href"), title.take(200), thumb)
    }

    fun nextPageUrl(doc: Document): String? {
        doc.selectFirst("link[rel=next]")?.absUrl("href")?.takeIf { it.isNotBlank() }?.let { return it }
        doc.selectFirst("a[rel=next]")?.absUrl("href")?.takeIf { it.isNotBlank() }?.let { return it }
        return doc.select("a[href]").firstOrNull {
            val t = it.text().trim().lowercase()
            t == "next" || t == "next »" || t == "»" || t == "›" || t == "next page" || t == "older"
        }?.absUrl("href")?.takeIf { it.isNotBlank() }
    }

    // ---------- Title / series / movie pages ----------

    private val metaTypes = setOf("Movie", "TVSeries", "TVSeason", "TVEpisode", "Episode", "VideoObject", "CreativeWorkSeries", "Series")

    fun pageMeta(doc: Document): PageMeta {
        val ld = jsonLd(doc).firstOrNull { o -> o.types().any { it in metaTypes } }
        fun og(p: String) = doc.selectFirst("meta[property=$p]")?.attr("content")?.takeIf { it.isNotBlank() }
        val genre = ld?.get("genre")?.let { g ->
            when (g) {
                is JsonArray -> g.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                is JsonPrimitive -> listOfNotNull(g.contentOrNull)
                else -> emptyList()
            }
        }.orEmpty()
        return PageMeta(
            title = ld?.str("name") ?: og("og:title") ?: doc.selectFirst("h1")?.text()?.takeIf { it.isNotBlank() } ?: doc.title().takeIf { it.isNotBlank() },
            description = ld?.str("description") ?: og("og:description") ?: doc.selectFirst("meta[name=description]")?.attr("content")?.takeIf { it.isNotBlank() },
            image = ld?.str("image")?.let { absolute(doc.location(), it) } ?: og("og:image")?.let { absolute(doc.location(), it) },
            genres = genre,
            type = ld?.types()?.firstOrNull { it in metaTypes },
        )
    }

    private val episodeText = Regex("""(?i)(?:\bep(?:isode)?\.?\s*#?\s*(\d+(?:\.\d+)?)|\bs\d+\s*e(\d+)|^\s*(\d{1,4})\s*$|\be(\d{1,4})\b)""")
    private val episodeHref = Regex("""(?i)(?:episode|[-_/]ep|[-_/]e)[-_/ ]?(\d+(?:\.\d+)?)(?:[/?#.\-_]|$)""")

    /** Anchors that look like episode links, newest (highest number) first. */
    fun detectEpisodes(doc: Document): List<EpisodeLink> {
        val found = LinkedHashMap<String, EpisodeLink>()
        for (a in doc.select("a[href]")) {
            if (!usableLink(a) || insideChrome(a)) continue
            val text = a.text().trim()
            val href = a.attr("href")
            val num = episodeText.find(text)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.toFloatOrNull()
                ?: episodeHref.find(href)?.groupValues?.get(1)?.toFloatOrNull()
                ?: continue
            val url = a.absUrl("href")
            if (url == doc.location()) continue
            found.putIfAbsent(url, EpisodeLink(url, text.ifBlank { "Episode ${num.toInt()}" }.take(120), num))
        }
        val list = found.values.toList()
        // A real episode list has distinct numbers; otherwise it's likely pagination or noise.
        if (list.map { it.number }.toSet().size < 2) return emptyList()
        return list.distinctBy { it.number }.sortedByDescending { it.number }
    }

    // ---------- Video ----------

    private val mediaRegex = Regex("""https?:\\?/\\?/[^\s"'<>]+?\.(m3u8|mpd|mp4|webm)(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)

    fun detectVideos(doc: Document, html: String = doc.outerHtml()): List<VideoCandidate> {
        val out = LinkedHashMap<String, VideoCandidate>()
        fun add(url: String?, label: String = "") {
            val u = url?.replace("\\/", "/")?.trim().orEmpty()
            if (u.isBlank() || u.startsWith("blob:") || u.startsWith("data:")) return
            val abs = absolute(doc.location(), u)
            val kind = when {
                abs.substringBefore('?').endsWith(".m3u8", true) -> VideoKind.HLS
                abs.substringBefore('?').endsWith(".mpd", true) -> VideoKind.DASH
                else -> VideoKind.DIRECT
            }
            out.putIfAbsent(abs, VideoCandidate(abs, kind, label))
        }
        for (o in jsonLd(doc)) {
            if ("VideoObject" in o.types() || o.str("contentUrl") != null) add(o.str("contentUrl"), o.str("name").orEmpty())
        }
        for (p in listOf("og:video", "og:video:url", "og:video:secure_url")) {
            doc.select("meta[property=$p]").forEach { add(it.attr("content")) }
        }
        doc.select("video[src]").forEach { add(it.absUrl("src")) }
        doc.select("video source[src]").forEach { add(it.absUrl("src"), it.attr("label").ifBlank { it.attr("size") }) }
        doc.select("script:not([type=application/ld+json])").forEach { s ->
            mediaRegex.findAll(s.data()).forEach { add(it.value) }
        }
        if (out.isEmpty()) mediaRegex.findAll(html).forEach { add(it.value) }
        doc.select("iframe[src], iframe[data-src]").forEach {
            val src = it.absUrl("src").ifBlank { it.absUrl("data-src") }
            if (src.isNotBlank() && !src.contains("ads", true) && !src.startsWith("about:")) {
                out.putIfAbsent(src, VideoCandidate(src, VideoKind.EMBED, "Embedded player"))
            }
        }
        return out.values.sortedBy { if (it.kind == VideoKind.EMBED) 1 else 0 }
    }

    /** Never try to play DRM-protected streams; the site's own player is the only way. */
    fun looksDrmProtected(html: String): Boolean {
        val h = html.lowercase()
        return "widevine" in h || "playready" in h || "contentprotection" in h || "fairplay" in h
    }

    // ---------- Whole-page verdict ----------

    fun classify(doc: Document): PageKind {
        val meta = pageMeta(doc)
        if (detectEpisodes(doc).size >= 2) return PageKind.SERIES
        if (meta.type in setOf("TVSeries", "CreativeWorkSeries", "Series", "TVSeason")) return PageKind.SERIES
        if (detectVideos(doc).any { it.kind != VideoKind.EMBED } || meta.type in setOf("Movie", "TVEpisode", "Episode", "VideoObject")) {
            return PageKind.MOVIE_OR_EPISODE
        }
        if (detectListing(doc) != null) return PageKind.LISTING
        return PageKind.UNKNOWN
    }

    /** True for Cloudflare / similar challenge pages and login walls. The user must pass these themselves. */
    fun looksBlocked(code: Int, html: String): Boolean {
        if (code == 403 || code == 503 || code == 429) {
            val h = html.lowercase()
            if ("just a moment" in h || "cf-chl" in h || "challenge-platform" in h || "captcha" in h || "attention required" in h) return true
            return code == 403
        }
        val h = html.take(6000).lowercase()
        return "just a moment..." in h && "cloudflare" in h
    }
}
// <-- KANSHO
