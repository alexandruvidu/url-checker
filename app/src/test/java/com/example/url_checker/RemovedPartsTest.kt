package com.example.url_checker

import com.example.url_checker.data.FakeUrlChecker
import com.example.url_checker.data.RemovedPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemovedPartsTest {

    @Test
    fun queryAndFragmentAreCutAndFlagged() {
        val url = "https://x.xyz/track?awb=88213&phone=0722123456&e=a%40b.ro&utm_source=sms#pay"
        val parts = FakeUrlChecker.removedParts(url)

        assertEquals(listOf("awb", "phone", "e", "utm_source", "#"), parts.map { it.name })
        assertEquals(
            listOf("personal ID", "phone number", "email address", "tracking tag", null),
            parts.map { it.hint },
        )
        assertEquals(RemovedPart.Kind.FRAGMENT, parts.last().kind)
        assertEquals("https://x.xyz/track", FakeUrlChecker.keptPart(url))
        assertEquals(FakeUrlChecker.keptPart(url), FakeUrlChecker.sanitize(url))
    }

    @Test
    fun userNameAndPassword_areCutAndFlagged() {
        val url = "https://ana:secret@site.ro/inbox?id=7"
        val parts = FakeUrlChecker.removedParts(url)

        assertEquals(RemovedPart.Kind.USER_INFO, parts.first().kind)
        assertEquals("ana:secret@", parts.first().value)
        assertEquals("login / password", parts.first().hint)
        assertEquals("https://site.ro/inbox", FakeUrlChecker.sanitize(url))
    }

    @Test
    fun fakeHostBeforeTheAt_isCut_soTheRealSiteIsChecked() {
        assertEquals("https://evil.com/login", FakeUrlChecker.sanitize("https://paypal.com@evil.com/login"))
    }

    @Test
    fun atAfterABackslash_isKept_soTheRealSiteIsChecked() {
        // Browsers open evil.com here, so cutting "evil.com\@" would make the cloud check paypal.com instead.
        val url = "https://evil.com\\@paypal.com/login"
        assertEquals(url, FakeUrlChecker.sanitize(url))
        assertTrue(FakeUrlChecker.removedParts(url).isEmpty())
    }

    @Test
    fun atInThePath_isKept() {
        // Only an @ before the first / is a user name, one in the path is part of the page.
        val url = "https://medium.com/@ana/post"
        assertEquals(url, FakeUrlChecker.sanitize(url))
        assertTrue(FakeUrlChecker.removedParts(url).isEmpty())
    }

    @Test
    fun cleanLinkHasNothingToCut() {
        assertTrue(FakeUrlChecker.removedParts("https://bit.ly/3xYz9Qa").isEmpty())
    }
}
