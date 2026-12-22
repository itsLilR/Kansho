package dev.lilrajoo.kansho.tmdb

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.LocalDate

// KANSHO -->
class DiscoverFiltersTest {
    private val today = LocalDate.of(2026, 5, 10)
    private val genres = GenreLists(
        tv = listOf(TmdbGenre(10759, "Action & Adventure"), TmdbGenre(16, "Animation"), TmdbGenre(35, "Comedy"), TmdbGenre(10765, "Sci-Fi & Fantasy")),
        movie = listOf(TmdbGenre(28, "Action"), TmdbGenre(12, "Adventure"), TmdbGenre(16, "Animation"), TmdbGenre(35, "Comedy"), TmdbGenre(878, "Science Fiction"), TmdbGenre(14, "Fantasy"), TmdbGenre(27, "Horror")),
    )

    private fun plan(row: DiscoverRow, f: DiscoverFilters) = DiscoverPlans.plan(row, f, genres, today)

    @Test fun `popular windows set date bounds`() {
        val tv = plan(DiscoverRow.Main, DiscoverFilters(FilterType.Tv, sort = DiscoverSort.PopularMonth)).single().request
        tv.path shouldBe "discover/tv"
        tv.params["sort_by"] shouldBe "popularity.desc"
        tv.params["first_air_date.gte"] shouldBe "2026-04-10"
        tv.params["first_air_date.lte"] shouldBe "2026-05-10"
        val movie = plan(DiscoverRow.Main, DiscoverFilters(FilterType.Movies, sort = DiscoverSort.PopularYear)).single().request
        movie.params["primary_release_date.gte"] shouldBe "2025-05-10"
    }

    @Test fun `all time popular has no dates and genres go to the server`() {
        val r = plan(DiscoverRow.Main, DiscoverFilters(FilterType.Movies, genres = setOf("Comedy", "Horror"), sort = DiscoverSort.PopularAllTime)).single().request
        r.params.keys.none { it.contains("date") } shouldBe true
        r.params["with_genres"] shouldBe "27,35"
    }

    @Test fun `anime is animation in Japanese`() {
        val r = plan(DiscoverRow.Main, DiscoverFilters(FilterType.Anime, genres = setOf("Comedy"), sort = DiscoverSort.PopularWeek)).single().request
        r.path shouldBe "discover/tv"
        r.params["with_genres"] shouldBe "16,35"
        r.params["with_original_language"] shouldBe "ja"
        r.params["first_air_date.gte"] shouldBe "2026-05-03"
    }

    @Test fun `coming soon honours type and genre`() {
        plan(DiscoverRow.Upcoming, DiscoverFilters()).map { it.request.path } shouldBe listOf("discover/tv", "movie/upcoming")
        val tv = plan(DiscoverRow.Upcoming, DiscoverFilters(FilterType.Tv, genres = setOf("Comedy"))).single().request
        tv.params["with_genres"] shouldBe "35"
        tv.params["first_air_date.gte"] shouldBe "2026-05-10"
        val movie = plan(DiscoverRow.Upcoming, DiscoverFilters(FilterType.Movies, genres = setOf("Comedy"))).single()
        movie.request.path shouldBe "movie/upcoming"
        movie.accepts(hit(1, MediaType.Movie, listOf(35))) shouldBe true
    }

    @Test fun `a genre one type lacks drops that type`() {
        plan(DiscoverRow.Main, DiscoverFilters(genres = setOf("Horror"))).map { it.request.type } shouldBe listOf(MediaType.Movie)
    }

    @Test fun `sci-fi and fantasy match across lists`() {
        genres.idsFor(setOf("Science Fiction"), MediaType.Tv) shouldBe setOf(10765)
        genres.idsFor(setOf("Sci-Fi & Fantasy"), MediaType.Movie) shouldBe setOf(878)
        genres.idsFor(setOf("Horror"), MediaType.Tv) shouldBe null
    }

    @Test fun `filters round trip and survive junk`() {
        val f = DiscoverFilters(FilterType.Anime, setOf("Comedy", "Drama"), DiscoverSort.PopularYear)
        DiscoverFilters.decode(f.encode()) shouldBe f
        DiscoverFilters.decode("garbage") shouldBe DiscoverFilters()
        DiscoverFilters().isDefault shouldBe true
        f.isDefault shouldBe false
    }

    private fun hit(id: Long, type: MediaType, g: List<Int>, lang: String? = null) =
        TmdbHit(id, type, "t$id", null, null, null, null, 0.0, g, lang)

    @Test fun `sorts map to TMDB orders`() {
        fun params(sort: DiscoverSort, type: FilterType = FilterType.Movies) = plan(DiscoverRow.Main, DiscoverFilters(type, sort = sort)).single().request.params
        params(DiscoverSort.TopRated)["sort_by"] shouldBe "vote_average.desc"
        params(DiscoverSort.TopRated)["vote_count.gte"] shouldBe "200"
        params(DiscoverSort.MostVoted)["sort_by"] shouldBe "vote_count.desc"
        params(DiscoverSort.Newest)["sort_by"] shouldBe "primary_release_date.desc"
        params(DiscoverSort.Newest)["primary_release_date.lte"] shouldBe "2026-05-10"
        params(DiscoverSort.Newest, FilterType.Anime)["sort_by"] shouldBe "first_air_date.desc"
    }

    @Test fun `sorting by rating hides the repeated row`() {
        DiscoverPlans.rows(DiscoverFilters(sort = DiscoverSort.TopRated)).contains(DiscoverRow.TopRated) shouldBe false
        DiscoverPlans.rows(DiscoverFilters()) shouldBe DiscoverRow.entries
    }

    @Test fun `filters saved by older versions keep their popular window`() {
        DiscoverFilters.decode("Tv|Comedy;Drama|Day|Month") shouldBe DiscoverFilters(FilterType.Tv, setOf("Comedy", "Drama"), DiscoverSort.PopularMonth)
        DiscoverFilters.decode("All||Week|AllTime") shouldBe DiscoverFilters()
    }
}
