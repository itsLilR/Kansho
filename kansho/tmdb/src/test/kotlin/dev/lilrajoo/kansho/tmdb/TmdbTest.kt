package dev.lilrajoo.kansho.tmdb

import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

// KANSHO -->
class TmdbTest {
    private val searchJson = """{"page":1,"results":[
        {"id":1,"media_type":"person","name":"Someone"},
        {"id":603,"media_type":"movie","title":"The Matrix","original_title":"The Matrix","release_date":"1999-03-30","popularity":80.5,"poster_path":"/m.jpg"},
        {"id":604,"media_type":"tv","name":"The Matrix Show","first_air_date":"2005-01-01"}]}"""

    @Test fun `search skips people and reads years`() {
        val hits = TmdbParser.parseSearch(searchJson)
        hits shouldHaveSize 2
        hits[0].type shouldBe MediaType.Movie
        hits[0].year shouldBe 1999
        hits[1].title shouldBe "The Matrix Show"
        hits[1].year shouldBe 2005
    }

    @Test fun `typed endpoint uses fallback type`() {
        TmdbParser.parseSearch("""{"results":[{"id":5,"name":"X","first_air_date":"2020-02-02"}]}""", MediaType.Tv)
            .single().type shouldBe MediaType.Tv
    }

    @Test fun `details parse genres cast and seasons`() {
        val d = TmdbParser.parseDetails(
            """{"id":9,"name":"Show","first_air_date":"2011-04-17","overview":"o","tagline":"",
            "genres":[{"id":1,"name":"Drama"}],"vote_average":8.4,"vote_count":10,"poster_path":"/p","backdrop_path":"/b",
            "credits":{"cast":[{"name":"A","character":"B"},{"name":"C","character":""}]},
            "origin_country":["US"],"seasons":[{"season_number":1,"name":"Season 1","air_date":"2011-04-17"}],"unknown":1}""",
            MediaType.Tv,
        )
        d.genres shouldBe listOf("Drama")
        d.originCountry shouldBe listOf("US")
        d.tagline shouldBe null
        d.rating shouldBe 8.4
        d.cast[1].character shouldBe null
        d.seasons.single().number shouldBe 1
        TmdbImages.poster(d.posterPath) shouldBe "https://image.tmdb.org/t/p/w500/p"
    }

    @Test fun `unrated shows have no rating`() {
        TmdbParser.parseDetails("""{"id":1,"title":"T","vote_average":0.0,"vote_count":0}""", MediaType.Movie)
            .rating shouldBe null
    }

    @Test fun `season parse reads episodes`() {
        val s = TmdbParser.parseSeason(
            """{"season_number":2,"name":"S2","episodes":[{"episode_number":1,"name":"Pilot","air_date":"2020-01-01"}]}""",
        )
        s.number shouldBe 2
        s.episodes.single().name shouldBe "Pilot"
    }

    @Test fun `splits trailing year`() {
        TmdbMatcher.splitYear("Dune (2021)") shouldBe ("Dune" to 2021)
        TmdbMatcher.splitYear("Dune") shouldBe ("Dune" to null)
        TmdbMatcher.splitYear("2001 A Space Odyssey") shouldBe ("2001 A Space Odyssey" to null)
    }

    private fun hit(id: Long, title: String, year: Int?) =
        TmdbHit(id, MediaType.Movie, title, null, year, null, null, 1.0)

    @Test fun `ranks exact title and year first`() {
        val hits = listOf(hit(1, "Dune", 1984), hit(2, "Dune", 2021), hit(3, "Dune Part Two", 2024))
        TmdbMatcher.rank("Dune (2021)", hits).first().id shouldBe 2
    }

    @Test fun `auto matches only a single exact hit`() {
        TmdbMatcher.confidentMatch("Inception", listOf(hit(1, "Inception", 2010), hit(2, "Inception: The Cobol Job", 2010)))
            ?.id shouldBe 1
        TmdbMatcher.confidentMatch("Dune", listOf(hit(1, "Dune", 1984), hit(2, "Dune", 2021))) shouldBe null
        TmdbMatcher.confidentMatch("Dune 2021", listOf(hit(1, "Dune", 1984), hit(2, "Dune", 2021)))?.id shouldBe 2
        TmdbMatcher.confidentMatch("Dune (2021)", listOf(hit(1, "Dune", 1984), hit(2, "Dune", 2021)))?.id shouldBe 2
        TmdbMatcher.confidentMatch("Inception (1999)", listOf(hit(1, "Inception", 2010))) shouldBe null
    }
}
// <-- KANSHO

// KANSHO -->
class TmdbCountryTest {
    @Test fun `movie falls back to production countries`() {
        TmdbParser.parseDetails("""{"id":1,"title":"T","production_countries":[{"iso_3166_1":"JP","name":"Japan"}]}""", MediaType.Movie)
            .originCountry shouldBe listOf("JP")
    }
}
// <-- KANSHO
