package mihon.domain.migration.usecases

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter

// KANSHO -->
class ChapterProgressMatcherTest {

    private fun ch(id: Long, number: Double, read: Boolean = false, bookmark: Boolean = false) =
        Chapter.create().copy(id = id, chapterNumber = number, read = read, bookmark = bookmark, dateFetch = id * 10)

    @Test
    fun `matching number copies read state`() {
        val result = ChapterProgressMatcher.apply(listOf(ch(10, 1.0), ch(11, 2.0)), listOf(ch(1, 1.0, read = true)))
        result[0].first.read shouldBe true
        result[1].first.read shouldBe false
    }

    @Test
    fun `unmatched episodes are not marked read up to last read`() {
        val prev = listOf(ch(1, 1.0, read = true), ch(2, 5.0, read = true))
        val result = ChapterProgressMatcher.apply(listOf(ch(10, 3.0), ch(11, 4.0)), prev)
        result.all { !it.first.read && it.second == null } shouldBe true
    }

    @Test
    fun `unrecognized numbers never match`() {
        val result = ChapterProgressMatcher.apply(listOf(ch(10, -1.0)), listOf(ch(1, -1.0, read = true)))
        result[0].first.read shouldBe false
    }

    @Test
    fun `duplicate numbers on either side are ambiguous`() {
        val prev = listOf(ch(1, 1.0, read = true), ch(2, 1.0, read = true))
        ChapterProgressMatcher.apply(listOf(ch(10, 1.0)), prev)[0].first.read shouldBe false
        val dupTargets = ChapterProgressMatcher.apply(listOf(ch(10, 1.0), ch(11, 1.0)), listOf(ch(1, 1.0, read = true)))
        dupTargets.none { it.first.read } shouldBe true
    }

    @Test
    fun `bookmark carried over on match`() {
        val result = ChapterProgressMatcher.apply(listOf(ch(10, 1.0)), listOf(ch(1, 1.0, bookmark = true)))
        result[0].first.bookmark shouldBe true
    }
}
// <-- KANSHO
