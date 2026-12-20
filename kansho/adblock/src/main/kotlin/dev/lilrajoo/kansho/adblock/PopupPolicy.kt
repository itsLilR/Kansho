package dev.lilrajoo.kansho.adblock

import java.util.concurrent.ConcurrentHashMap

/**
 * Pop-ups and new windows are blocked unless the user allowed them: once (the next one only) or always for the site.
 * [onAlwaysChanged] lets the owner persist the always-allowed hosts.
 */
class PopupPolicy(
    alwaysAllowed: Set<String> = emptySet(),
    private val onAlwaysChanged: (Set<String>) -> Unit = {},
) {
    private val always = ConcurrentHashMap.newKeySet<String>().apply { addAll(alwaysAllowed) }
    private val once = ConcurrentHashMap.newKeySet<String>()

    /** Whether a pop-up opened by a page of [host] may open. An "allow once" is spent here. */
    fun shouldAllow(host: String): Boolean = host in always || once.remove(host)

    fun allowOnce(host: String) {
        once.add(host)
    }

    fun allowAlways(host: String) {
        always.add(host)
        onAlwaysChanged(always.toSet())
    }

    fun revoke(host: String) {
        always.remove(host)
        once.remove(host)
        onAlwaysChanged(always.toSet())
    }

    fun alwaysAllowedHosts(): Set<String> = always.toSet()
}
