package dev.lilrajoo.kansho.player

import eu.kanade.tachiyomi.ui.player.TrackNode
import eu.kanade.tachiyomi.ui.player.toObject
import `is`.xyz.mpv.MPVNode
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// KANSHO -->
class MpvNodeTest {
    @Test
    fun `tracks are read whatever their titles and tags hold`() {
        val track = MPVNode.MapNode(
            mapOf(
                "id" to MPVNode.IntNode(1),
                "type" to MPVNode.StringNode("audio"),
                "title" to MPVNode.StringNode("The \"best\" one"),
                "default" to MPVNode.BooleanNode(true),
                "demux-fps" to MPVNode.DoubleNode(23.976),
                "metadata" to MPVNode.MapNode(mapOf("id3v2_priv.timestamp" to MPVNode.StringNode("\\x00\\x0d"))),
            ),
        )
        val read = MPVNode.ArrayNode(arrayOf(track)).toObject<List<TrackNode>>(Json { ignoreUnknownKeys = true }).single()
        assertEquals(listOf(1, "audio", "The \"best\" one", true, 23.976), listOf(read.id, read.type, read.title, read.default, read.demuxFps))
    }
}
// <-- KANSHO
