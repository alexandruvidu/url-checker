package com.example.url_checker.data.remote

import com.example.url_checker.data.Verdict
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.create
import java.io.IOException
import java.util.concurrent.TimeUnit

class CloudClassifiersTest {

    private val strippedUrl = "https://bt-secure-login.ro-account.com/update"

    private lateinit var safeBrowsingServer: MockWebServer
    private lateinit var urlhausServer: MockWebServer
    private val client = OkHttpClient.Builder().callTimeout(2, TimeUnit.SECONDS).build()

    @Before
    fun setUp() {
        safeBrowsingServer = MockWebServer().apply { start() }
        urlhausServer = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        safeBrowsingServer.shutdown()
        urlhausServer.shutdown()
    }

    private fun safeBrowsing() = SafeBrowsingClassifier(
        RemoteModule.retrofit(safeBrowsingServer.url("/").toString(), client).create<SafeBrowsingApi>(),
        apiKey = "test-sb-key",
    )

    private fun urlhaus() = UrlhausClassifier(
        RemoteModule.retrofit(urlhausServer.url("/").toString(), client).create<UrlhausApi>(),
        authKey = "test-uh-key",
    )

    private fun combined() = CombinedCloudClassifier(
        linkedMapOf(SafeBrowsingClassifier.NAME to safeBrowsing(), UrlhausClassifier.NAME to urlhaus()),
    )

    private fun json(body: String) = MockResponse().setBody(body).setHeader("Content-Type", "application/json")

    private val sbListed = """{"matches":[{"threatType":"SOCIAL_ENGINEERING","platformType":"ANY_PLATFORM",
        |"threat":{"url":"x"},"cacheDuration":"300s","threatEntryType":"URL"}]}""".trimMargin()
    private val sbNotListed = "{}"
    private val uhListed = """{"query_status":"ok","id":"123","url_status":"online","threat":"malware_download"}"""
    private val uhNotListed = """{"query_status":"no_results"}"""

    // --- Safe Browsing ---

    @Test
    fun safeBrowsing_listed_isPhishing() = runBlocking {
        safeBrowsingServer.enqueue(json(sbListed))
        val result = safeBrowsing().classify(strippedUrl)
        assertEquals(Verdict.PHISHING, result.verdict)
        assertNull(result.score)
        assertEquals("Listed: SOCIAL_ENGINEERING", result.signals.single().result)
        assertTrue(result.signals.single().bad)
    }

    @Test
    fun safeBrowsing_notListed_isSafe() = runBlocking {
        safeBrowsingServer.enqueue(json(sbNotListed))
        val result = safeBrowsing().classify(strippedUrl)
        assertEquals(Verdict.SAFE, result.verdict)
        assertEquals("Not listed", result.signals.single().result)
        assertFalse(result.signals.single().bad)
    }

    @Test
    fun safeBrowsing_sendsKeyAndExpectedRequest() = runBlocking {
        safeBrowsingServer.enqueue(json(sbNotListed))
        safeBrowsing().classify(strippedUrl)
        val request = safeBrowsingServer.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v4/threatMatches:find", request.requestUrl!!.encodedPath)
        assertEquals("test-sb-key", request.requestUrl!!.queryParameter("key"))
        val body = request.body.readUtf8()
        listOf("MALWARE", "SOCIAL_ENGINEERING", "UNWANTED_SOFTWARE", "ANY_PLATFORM", "\"URL\"")
            .forEach { assertTrue("request body should contain $it", it in body) }
    }

    @Test(expected = IOException::class)
    fun safeBrowsing_serverError_throwsIOException(): Unit = runBlocking {
        safeBrowsingServer.enqueue(MockResponse().setResponseCode(500))
        safeBrowsing().classify(strippedUrl)
    }

    @Test(expected = IOException::class)
    fun safeBrowsing_connectionDropped_throwsIOException(): Unit = runBlocking {
        safeBrowsingServer.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        safeBrowsing().classify(strippedUrl)
    }

    // --- URLhaus ---

    @Test
    fun urlhaus_listed_isPhishing() = runBlocking {
        urlhausServer.enqueue(json(uhListed))
        val result = urlhaus().classify(strippedUrl)
        assertEquals(Verdict.PHISHING, result.verdict)
        assertEquals("Listed: malware_download", result.signals.single().result)
    }

    @Test
    fun urlhaus_notListed_isSafe() = runBlocking {
        urlhausServer.enqueue(json(uhNotListed))
        val result = urlhaus().classify(strippedUrl)
        assertEquals(Verdict.SAFE, result.verdict)
        assertEquals("Not listed", result.signals.single().result)
    }

    @Test
    fun urlhaus_sendsAuthKeyAndFormField() = runBlocking {
        urlhausServer.enqueue(json(uhNotListed))
        urlhaus().classify(strippedUrl)
        val request = urlhausServer.takeRequest()
        assertEquals("/v1/url/", request.requestUrl!!.encodedPath)
        assertEquals("test-uh-key", request.getHeader("Auth-Key"))
        assertEquals("url=https%3A%2F%2Fbt-secure-login.ro-account.com%2Fupdate", request.body.readUtf8())
    }

    @Test(expected = IOException::class)
    fun urlhaus_unexpectedStatus_throwsIOException(): Unit = runBlocking {
        urlhausServer.enqueue(json("""{"query_status":"unknown_auth_key"}"""))
        urlhaus().classify(strippedUrl)
    }

    // --- Combined ---

    @Test
    fun combined_eitherListed_isPhishing_andKeepsBothSignals() = runBlocking {
        safeBrowsingServer.enqueue(json(sbNotListed))
        urlhausServer.enqueue(json(uhListed))
        val result = combined().classify(strippedUrl)
        assertEquals(Verdict.PHISHING, result.verdict)
        assertEquals(
            listOf(SafeBrowsingClassifier.NAME, UrlhausClassifier.NAME),
            result.signals.map { it.name },
        )
    }

    @Test
    fun combined_neitherListed_isSafe() = runBlocking {
        safeBrowsingServer.enqueue(json(sbNotListed))
        urlhausServer.enqueue(json(uhNotListed))
        assertEquals(Verdict.SAFE, combined().classify(strippedUrl).verdict)
    }

    @Test
    fun combined_oneSourceFails_butOtherListsIt_isPhishing() = runBlocking {
        safeBrowsingServer.enqueue(json(sbListed))
        urlhausServer.enqueue(MockResponse().setResponseCode(500))
        val result = combined().classify(strippedUrl)
        assertEquals(Verdict.PHISHING, result.verdict)
        val urlhausSignal = result.signals.single { it.name == UrlhausClassifier.NAME }
        assertEquals("Unavailable", urlhausSignal.result)
        assertFalse(urlhausSignal.bad)
    }

    @Test(expected = IOException::class)
    fun combined_safeBrowsingFails_urlhausNotListed_throwsIOException(): Unit = runBlocking {
        // URLhaus only lists malware, so its "Not listed" alone must not turn into SAFE.
        safeBrowsingServer.enqueue(MockResponse().setResponseCode(400))
        urlhausServer.enqueue(json(uhNotListed))
        combined().classify(strippedUrl)
    }

    @Test(expected = IOException::class)
    fun combined_urlhausFails_safeBrowsingNotListed_throwsIOException(): Unit = runBlocking {
        safeBrowsingServer.enqueue(json(sbNotListed))
        urlhausServer.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        combined().classify(strippedUrl)
    }

    @Test(expected = IOException::class)
    fun combined_bothFail_throwsIOException(): Unit = runBlocking {
        safeBrowsingServer.enqueue(MockResponse().setResponseCode(500))
        urlhausServer.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        combined().classify(strippedUrl)
    }

    // --- Privacy: only the stripped URL leaves the phone ---

    @Test
    fun onlyTheStrippedUrlIsSent() = runBlocking {
        safeBrowsingServer.enqueue(json(sbNotListed))
        urlhausServer.enqueue(json(uhNotListed))
        combined().classify(strippedUrl)
        val sbBody = safeBrowsingServer.takeRequest().body.readUtf8()
        val uhBody = urlhausServer.takeRequest().body.readUtf8()
        assertTrue(""""url":"$strippedUrl"""" in sbBody)
        assertEquals("url=https%3A%2F%2Fbt-secure-login.ro-account.com%2Fupdate", uhBody)
    }

    @Test
    fun urlWithQueryFragmentOrPassword_isRefused_andNothingIsSent() = runBlocking {
        val unstripped = listOf(
            "$strippedUrl?id=88213&phone=0722",
            "$strippedUrl#token=abc",
            "https://ana:secret@bt-secure-login.ro-account.com/update",
        )
        for (url in unstripped) {
            for (classifier in listOf(safeBrowsing(), urlhaus(), combined())) {
                try {
                    classifier.classify(url)
                    fail("${classifier::class.simpleName} accepted $url")
                } catch (expected: IllegalArgumentException) {
                }
            }
        }
        assertEquals(0, safeBrowsingServer.requestCount)
        assertEquals(0, urlhausServer.requestCount)
    }

    @Test
    fun atAfterABackslash_isNotALogin_soTheLinkMaySend() {
        // The host is evil.com, the rest is the path, so the guard lets it through to be checked.
        requireStripped("https://evil.com\\@paypal.com/login")
    }
}
