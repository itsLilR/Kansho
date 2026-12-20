package eu.kanade.tachiyomi.ui.more

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

// KANSHO -->
class KanshoRoadmapParseTest {
    private val readme = """
        # App
        ## Roadmap
        - [x] **Done:** old
        ### Fixes
        - [ ] **Home layout:** fixed
        - [x] **Gone:** done
        ### Features
        - [ ] **Auto categories:** sorted
        - [ ] plain item
        ### Empty
        - [x] nothing left
        ## License
        - [ ] not roadmap
    """.trimIndent()

    @Test fun `groups unchecked items under their headings`() {
        val s = KanshoRoadmapScreen.parseRoadmap(readme)
        s.map { it.title } shouldBe listOf("Fixes", "Features")
        s[0].items shouldBe listOf("Home layout: fixed")
        s[1].items shouldBe listOf("Auto categories: sorted", "plain item")
    }

    @Test fun `no roadmap means no sections`() {
        KanshoRoadmapScreen.parseRoadmap("# Nothing").size shouldBe 0
    }
}
// <-- KANSHO
