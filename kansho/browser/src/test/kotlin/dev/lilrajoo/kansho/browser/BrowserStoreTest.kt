package dev.lilrajoo.kansho.browser

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

// KANSHO -->
class BrowserStoreTest {
    @TempDir
    lateinit var dir: File

    @Test
    fun `tabs and bookmarks survive a restart`() {
        val file = File(dir, "store.json")
        val first = BrowserStore(file)
        first.toggleBookmark("https://a.example/", "A")
        first.saveTabs(listOf("https://a.example/", "https://b.example/"), 1)

        val second = BrowserStore(file)
        assertTrue(second.isBookmarked("https://a.example/"))
        assertEquals(listOf("https://a.example/", "https://b.example/"), second.openTabs)
        assertEquals(1, second.selectedTab)
        assertFalse(File(dir, "store.json.tmp").exists())
    }

    @Test
    fun `a corrupt file starts empty instead of crashing`() {
        val file = File(dir, "store.json").apply { writeText("{not json") }
        assertTrue(BrowserStore(file).bookmarks.isEmpty())
    }

    @Test
    fun `only http downloads are handed to the download manager`() {
        assertTrue(isDownloadable("https://x.example/a.mp4"))
        assertFalse(isDownloadable("blob:https://x.example/1234"))
        assertFalse(isDownloadable("data:text/plain;base64,AA=="))
    }
}
// <-- KANSHO
