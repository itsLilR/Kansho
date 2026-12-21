package dev.lilrajoo.kansho.library

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

// KANSHO -->
class ResumeFrameFilesTest {
    @Test
    fun `positions in the same ten second slot share a file`() {
        ResumeFrameFiles.name(7, 120_000) shouldBe ResumeFrameFiles.name(7, 129_999)
        ResumeFrameFiles.name(7, 120_000) shouldBe "7_12.jpg"
    }

    @Test
    fun `episode id is read back from the name`() {
        ResumeFrameFiles.episodeOf("42_3.jpg") shouldBe 42L
        ResumeFrameFiles.episodeOf("junk.jpg") shouldBe null
    }

    @Test
    fun `latest frame of an episode wins`(@TempDir dir: File) {
        val old = File(dir, "5_1.jpg").apply {
            writeText("a")
            setLastModified(1_000)
        }
        val new = File(dir, "5_9.jpg").apply {
            writeText("b")
            setLastModified(2_000)
        }
        val other = File(dir, "6_9.jpg").apply {
            writeText("c")
            setLastModified(3_000)
        }
        ResumeFrameFiles.latestFor(5, listOf(old, new, other)) shouldBe new
        ResumeFrameFiles.latestFor(8, listOf(old, new, other)) shouldBe null
    }
}
// <-- KANSHO
