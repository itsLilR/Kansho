package dev.lilrajoo.kansho.browser

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

// KANSHO -->
class ClearanceCookieTest {
    private val base = ClearanceCookie("cf_clearance", "abc", ".example.com", userAgent = "UA")

    @Test
    fun `strips the leading dot for the host and url`() {
        base.host shouldBe "example.com"
        base.url shouldBe "https://example.com/"
    }

    @Test
    fun `builds a secure domain set-cookie`() {
        base.toSetCookie(0) shouldBe "cf_clearance=abc; Domain=example.com; Path=/; Secure"
    }

    @Test
    fun `converts expiry to max-age and never goes negative`() {
        base.copy(expires = 1100.0).toSetCookie(1000) shouldBe
            "cf_clearance=abc; Domain=example.com; Path=/; Max-Age=100; Secure"
        base.copy(expires = 10.0).toSetCookie(1000).contains("Max-Age=0") shouldBe true
    }

    @Test
    fun `omits secure when not secure and defaults blank path`() {
        base.copy(secure = false, path = "").toSetCookie(0) shouldBe "cf_clearance=abc; Domain=example.com; Path=/"
    }

    @Test
    fun `rejects incomplete cookies`() {
        base.copy(name = "").isValid shouldBe false
        base.copy(value = "").isValid shouldBe false
        base.copy(domain = ".").isValid shouldBe false
        base.isValid shouldBe true
    }
}
// <-- KANSHO
