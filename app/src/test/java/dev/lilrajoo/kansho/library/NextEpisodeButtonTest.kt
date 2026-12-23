package dev.lilrajoo.kansho.library

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter

// KANSHO -->
class NextEpisodeButtonTest {
    private fun episode(number: Double, seen: Boolean = false, position: Long = 0) =
        Chapter.create().copy(chapterNumber = number, read = seen, lastPageRead = position)

    private fun label(vararg episodes: Chapter) = NextEpisodeButton.of(episodes.toList(), episodes.firstOrNull { !it.read })

    @Test
    fun `names the episode it opens`() {
        label(episode(1.0), episode(2.0)) shouldBe NextEpisodeButton(false, null, "1")
        label(episode(1.0, seen = true), episode(2.0)) shouldBe NextEpisodeButton(true, null, "2")
        label(episode(1.0, seen = true), episode(1.5)) shouldBe NextEpisodeButton(true, null, "1.5")
    }

    @Test
    fun `an episode left halfway counts as started`() {
        label(episode(1.0, position = 90_000), episode(2.0)) shouldBe NextEpisodeButton(true, null, "1")
    }

    @Test
    fun `takes the season out of the number`() {
        label(episode(10_010.0, seen = true), episode(20_003.0)) shouldBe NextEpisodeButton(true, 2, "3")
    }

    @Test
    fun `movies and unknown numbers have none`() {
        label(episode(1.0)) shouldBe NextEpisodeButton(false, null, null)
        label(episode(-1.0), episode(-1.0)) shouldBe NextEpisodeButton(false, null, null)
        label(episode(1.0, seen = true)) shouldBe NextEpisodeButton(true, null, null)
    }
}
// <-- KANSHO
