package dev.lilrajoo.kansho.websource

import io.kotest.matchers.shouldBe
import org.jsoup.Jsoup
import org.junit.jupiter.api.Test

// KANSHO -->
class TitleCatalogTest {
    private val base = "https://demo.example"
    private val shows = listOf(
        "456-the-simpsons-1989",
        "2734-law-order-special-victims-unit-1999",
        "5920-the-mentalist-2008",
        "549-law-order-1990",
        "1396-breaking-bad-2008",
        "11890-goede-tijden-slechte-tijden-1990",
    )

    @Test fun `learns how a site addresses titles and builds the same addresses`() {
        val address = TitleAddress.learn(shows.map { "$base/series/$it" })
        address shouldBe "$base/series/{id}-{slug}-{year}"
        fun fill(id: Long, title: String, year: Int?) = TitleAddress.fill(address!!, CatalogTitle(id, ShowKind.Tv, title, year, null))
        fill(2734, "Law & Order: Special Victims Unit", 1999) shouldBe "$base/series/${shows[1]}"
        fill(11890, "Goede Tijden, Slechte Tijden", 1990) shouldBe "$base/series/${shows[5]}"
        fill(7, "Pokémon", null) shouldBe "$base/series/7-pokemon"
    }

    @Test fun `plain ids work, named addresses are left alone`() {
        TitleAddress.learn((1..5).map { "$base/tv/10$it/" }) shouldBe "$base/tv/{id}/"
        TitleAddress.learn(listOf("a", "b", "c", "d", "e").map { "$base/tv/$it-show" }) shouldBe null
    }

    @Test fun `a title's own links are told from the menu's`() {
        val html = """<a href="/watch/movie/1003596">Watch</a><a href="/series/5920-the-mentalist-2008">x</a><a href="/watch/tv/5920/1/1">E1</a>"""
        val own = TitleAddress.ownLinks("$base/series/5920-the-mentalist-2008")!!
        Jsoup.parse(html, base).select(own).map { it.attr("href") } shouldBe listOf("/watch/tv/5920/1/1")
        TitleAddress.ownLinks("$base/some-show") shouldBe null
    }

    @Test fun `an id only counts when it names the same title`() {
        val card = Card("$base/series/5920-the-mentalist-2008", "The Mentalist", null)
        TitleAddress.matches(card, listOf("The Mentalist")) shouldBe true
        TitleAddress.matches(card, listOf("Some Other Show")) shouldBe false
        TitleAddress.matches(card, emptyList()) shouldBe false
    }

    @Test fun `the full list is picked from a page that also has banners, themes and services`() {
        val page = """
            <div class="hero"><a href="/watch/movie/1">Watch</a></div>
            <div class="themes">${(1..9).joinToString("") { """<a class="theme" href="/series?theme=$it"><img src="t.jpg">Theme $it</a>""" }}</div>
            <div class="services">${(1..8).joinToString("") { """<a class="service" href="/provider/$it"><img src="p.jpg">Service $it</a>""" }}</div>
            <div class="posters">${shows.joinToString("") { """<div class="card-in"><a class="block" href="/series/$it"><img src="a.jpg" alt="$it"><h3>$it</h3></a></div>""" }}</div>
        """
        // What was learned from the home page only fits the services here.
        val cards = KindPage.cards(Jsoup.parse(page, "$base/series"), ListingSelectors("a.service"), ShowKind.Tv)
        cards.map { it.url } shouldBe shows.map { "$base/series/$it" }
        KindPage.cards(Jsoup.parse(page, "$base/series"), ListingSelectors("a.service"), ShowKind.Movie) shouldBe emptyList()
    }

    @Test fun `search results leave out the lists that match too`() {
        val page = """<a href="/"><img src="logo.png"></a><a href="/movies">Movies</a>
            <a class="block" href="/series/${shows[2]}"><img src="a.jpg" alt="The Mentalist"></a>
            <a class="block" href="/movie/648544-the-mentalist-2011"><img src="b.jpg" alt="The Mentalist"></a>
            ${(1..9).joinToString("") { """<a class="folder" href="/list/x$it-best-movie"><img src="l.jpg"><h3>List $it</h3></a>""" }}"""
        KindPage.results(Jsoup.parse(page, "$base/search?q=mentalist"), ListingSelectors("a.folder")).map { it.url } shouldBe
            listOf("$base/series/${shows[2]}", "$base/movie/648544-the-mentalist-2011")
    }

    @Test fun `episodes addressed by id, season and number`() {
        val html = (1..3).joinToString("") { """<a href="/watch/tv/5920/2/$it">E$it 44m <h3>Name $it</h3> What happens</a>""" } + """<a href="/watch/movie/1003596">Watch</a>"""
        val doc = Jsoup.parse(html, "$base/series/5920-the-mentalist-2008")
        PageAnalyzer.episodeAddress(doc, 5920) shouldBe "$base/watch/tv/5920/{season}/{episode}"
        PageAnalyzer.episodeAddress(doc, 1) shouldBe null
        PageAnalyzer.detectEpisodes(doc).map { it.number to it.name } shouldBe (3 downTo 1).map { it.toFloat() to "Episode $it · Name $it" }
    }
}
// <-- KANSHO
