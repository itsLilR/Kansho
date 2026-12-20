package dev.lilrajoo.kansho.servers

// KANSHO -->
/**
 * Which video server to prefer. [remembered] is the one the user last picked for this series; [order] is the
 * user's list for the website (best first). Anything unlisted keeps the site's own order after the listed ones.
 */
data class ServerRanking(val remembered: String?, val order: List<String>) {

    /** Lower is better; [Int.MAX_VALUE] means "no opinion". */
    fun rank(name: String): Int {
        if (remembered != null && ServerOrder.matches(name, remembered)) return 0
        val i = order.indexOfFirst { ServerOrder.matches(name, it) }
        return if (i == -1) Int.MAX_VALUE else i + 1
    }

    val isEmpty: Boolean get() = remembered == null && order.isEmpty()
}

object ServerOrder {
    fun norm(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "")

    /** Same server: equal after normalising, or one contains the other ("Vidstream" vs "Vidstream HD"). */
    fun matches(a: String, b: String): Boolean {
        val x = norm(a)
        val y = norm(b)
        if (x.isEmpty() || y.isEmpty()) return false
        return x == y || (minOf(x.length, y.length) >= 4 && (x.contains(y) || y.contains(x)))
    }

    /**
     * Index of the candidate to try next: the best-ranked one that is still usable, ties by position. Null when
     * nothing is ranked at all, so callers keep their own default (the site's preferred video).
     */
    fun pick(names: List<String>, usable: List<Boolean>, ranking: ServerRanking): Int? {
        if (ranking.isEmpty) return null
        val best = names.indices
            .filter { usable.getOrElse(it) { false } }
            .minWithOrNull(compareBy({ ranking.rank(names[it]) }, { it }))
            ?: return null
        return best.takeIf { ranking.rank(names[it]) != Int.MAX_VALUE }
    }

    /** User list edits: move [name] one step up or down; no-ops at the ends. */
    fun move(order: List<String>, name: String, up: Boolean): List<String> {
        val i = order.indexOf(name)
        val j = if (up) i - 1 else i + 1
        if (i == -1 || j !in order.indices) return order
        return order.toMutableList().also {
            it[i] = order[j]
            it[j] = order[i]
        }
    }

    fun encode(order: List<String>) = order.joinToString("\n")
    fun decode(raw: String) = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()
}
// <-- KANSHO
