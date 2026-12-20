package eu.kanade.domain.anime.interactor

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

// KANSHO -->
class SeriesLanguageTest {
    @Test
    fun `falls back to global when nothing remembered`() {
        effectiveLanguages(null, "jpn") shouldBe "jpn"
        effectiveLanguages("  ", "jpn") shouldBe "jpn"
    }

    @Test
    fun `remembered language goes first and global stays as fallback`() {
        effectiveLanguages("eng", "jpn,fra") shouldBe "eng,jpn,fra"
        effectiveLanguages("jpn", "jpn,fra") shouldBe "jpn,fra"
    }

    @Test
    fun `rememberable language normalises codes and names`() {
        rememberableLanguage("JPN") shouldBe "jpn"
        rememberableLanguage("en") shouldBe "en"
        rememberableLanguage("English") shouldBe "en"
        rememberableLanguage("und") shouldBe null
        rememberableLanguage("") shouldBe null
    }
}
// <-- KANSHO
