package com.example.url_checker.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException

/**
 * Runs one call to a cloud source on Dispatchers.IO and measures how long it took.
 *
 * Every way the call can fail (no network, timeout, an HTTP error, a reply we cannot read)
 * becomes an IOException, so the repository has one thing to catch and can queue the check.
 */
internal suspend fun <T> timedCall(source: String, call: suspend () -> T): Pair<T, Int> =
    withContext(Dispatchers.IO) {
        val start = System.nanoTime()
        val result = try {
            call()
        } catch (e: HttpException) {
            throw IOException("$source answered HTTP ${e.code()}", e)
        } catch (e: SerializationException) {
            throw IOException("$source sent a reply we could not read", e)
        }
        result to ((System.nanoTime() - start) / 1_000_000).toInt()
    }

/**
 * Only the stripped URL (no user name or password, no query, no fragment) may leave the phone.
 * Failing loudly here catches a caller that passes the original URL by mistake.
 */
internal fun requireStripped(url: String) {
    // The host ends at the first / or \ (browsers treat them the same), and a login is an @ before that.
    val host = url.substringAfter("://").substringBefore('/').substringBefore('\\')
    require('?' !in url && '#' !in url && '@' !in host) { "Only the stripped URL may be sent to the cloud" }
}
