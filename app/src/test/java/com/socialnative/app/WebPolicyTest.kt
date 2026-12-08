package com.socialnative.app
import org.junit.Assert.*
import org.junit.Test

class WebPolicyTest {
    @Test fun trustedHosts() {
        assertTrue(WebPolicy.trusted("https://m.facebook.com/"))
        assertTrue(WebPolicy.trusted("https://www.facebook.com/messages/"))
    }
    @Test fun rejectsUntrustedUrls() {
        listOf("http://facebook.com", "https://facebook.com.evil.test",
            "https://evil.test/?facebook.com", "https://facebook.com@evil.test",
            "https://facebook.com:444", "javascript:alert(1)", "file:///tmp/a").forEach {
            assertFalse(it, WebPolicy.trusted(it))
        }
    }
}
