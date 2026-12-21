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

    @Test fun `trending uses the chosen window and type`() {
        plan(DiscoverRow.Trending, DiscoverFilters(FilterType.Tv, trending = TrendingWindow.Day)).single().request.path shouldBe "trending/tv/day"
        plan(DiscoverRow.Trending, DiscoverFilters(FilterType.Movies)).single().request.path shouldBe "trending/movie/week"
        plan(DiscoverRow.Trending, DiscoverFilters()).single().request.path shouldBe "trending/all/week"
    }

    @Test fun `trending filters genres on the client`() {
        val item = plan(DiscoverRow.Trending, DiscoverFilters(FilterType.Tv, genres = setOf("Comedy"))).single()
        item.needsClientFilter shouldBe true
        item.accepts(hit(1, MediaType.Tv, listOf(35, 18))) shouldBe true
        item.accepts(hit(2, MediaType.Tv, listOf(18))) shouldBe false
    }

    @Test fun `all-type trending maps a genre to each type's own id`() {
        val item = plan(DiscoverRow.Trending, DiscoverFilters(genres = setOf("Action"))).single()
        item.accepts(hit(1, MediaType.Tv, listOf(10759))) shouldBe true
        item.accepts(hit(2, MediaType.Movie, listOf(28))) shouldBe true
        item.accepts(hit(3, MediaType.Movie, listOf(12))) shouldBe false
    }

    @Test fun `popular windows set date bounds`() {
        val tv = plan(DiscoverRow.Popular, DiscoverFilters(FilterType.Tv, popular = PopularWindow.Month)).single().request
        tv.path shouldBe "discover/tv"
        tv.params["sort_by"] shouldBe "popularity.desc"
        tv.params["first_air_date.gte"] shouldBe "2026-04-10"
        tv.params["first_air_date.lte"] shouldBe "2026-05-10"
        val movie = plan(DiscoverRow.Popular, DiscoverFilters(FilterType.Movies, popular = PopularWindow.Year)).single().request
        movie.params["primary_release_date.gte"] shouldBe "2025-05-10"
    }

    @Test fun `all time popular has no dates and genres go to the server`() {
        val r = plan(DiscoverRow.Popular, DiscoverFilters(FilterType.Movies, genres = setOf("Comedy", "Horror"), popular = PopularWindow.AllTime)).single().request
        r.params.keys.none { it.contains("date") } shouldBe true
        r.params["with_genres"] shouldBe "27,35"
    }

    @Test fun `anime is animation in Japanese`() {
        val r = plan(DiscoverRow.Popular, DiscoverFilters(FilterType.Anime, genres = setOf("Comedy"), popular = PopularWindow.Week)).single().request
        r.path shouldBe "discover/tv"
        r.params["with_genres"] shouldBe "16,35"
        r.params["with_original_language"] shouldBe "ja"
        r.params["first_air_date.gte"] shouldBe "2026-05-03"
    }

    @Test fun `anime trending filters trending tv by animation and language`() {
        val item = plan(DiscoverRow.Trending, DiscoverFilters(FilterType.Anime)).single()
        item.request.path shouldBe "trending/tv/week"
        item.accepts(hit(1, MediaType.Tv, listOf(16, 35), "ja")) shouldBe true
        item.accepts(hit(2, MediaType.Tv, listOf(16), "en")) shouldBe false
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
        plan(DiscoverRow.Popular, DiscoverFilters(genres = setOf("Horror"))).map { it.request.type } shouldBe listOf(MediaType.Movie)
    }

    @Test fun `sci-fi and fantasy match across lists`() {
        genres.idsFor(setOf("Science Fiction"), MediaType.Tv) shouldBe setOf(10765)
        genres.idsFor(setOf("Sci-Fi & Fantasy"), MediaType.Movie) shouldBe setOf(878)
        genres.idsFor(setOf("Horror"), MediaType.Tv) shouldBe null
    }

    @Test fun `filters round trip and survive junk`() {
        val f = DiscoverFilters(FilterType.Anime, setOf("Comedy", "Drama"), TrendingWindow.Day, PopularWindow.Year)
        DiscoverFilters.decode(f.encode()) shouldBe f
        DiscoverFilters.decode("garbage") shouldBe DiscoverFilters()
        DiscoverFilters().isDefault shouldBe true
        f.isDefault shouldBe false
    }

    private fun hit(id: Long, type: MediaType, g: List<Int>, lang: String? = null) =
        TmdbHit(id, type, "t$id", null, null, null, null, 0.0, g, lang)

    @Test fun `trending this month uses popular releases of the last 30 days`() {
        val r = plan(DiscoverRow.Trending, DiscoverFilters(FilterType.Movies, trending = TrendingWindow.Month)).single().request
        r.path shouldBe "discover/movie"
        r.params["sort_by"] shouldBe "popularity.desc"
        r.params.containsKey("primary_release_date.gte") shouldBe true
    }
}
