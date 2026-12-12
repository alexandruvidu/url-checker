package com.example.url_checker.data.remote

import com.example.url_checker.BuildConfig
import com.example.url_checker.data.UrlClassifier
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create
import java.util.concurrent.TimeUnit

/** Builds the network stack. The app creates [cloudClassifier] once and shares it. */
object RemoteModule {

    const val SAFE_BROWSING_BASE_URL = "https://safebrowsing.googleapis.com/"
    const val URLHAUS_BASE_URL = "https://urlhaus-api.abuse.ch/"

    private val json = Json { ignoreUnknownKeys = true }

    fun okHttpClient(debug: Boolean = BuildConfig.DEBUG): OkHttpClient =
        OkHttpClient.Builder()
            .callTimeout(10, TimeUnit.SECONDS)
            .apply {
                if (debug) {
                    addInterceptor(
                        HttpLoggingInterceptor().apply {
                            // BASIC logs only the method and URL, never the body.
                            level = HttpLoggingInterceptor.Level.BASIC
                            // Keep both API keys out of logcat.
                            redactQueryParams("key")
                            redactHeader("Auth-Key")
                        },
                    )
                }
            }
            .build()

    fun retrofit(baseUrl: String, client: OkHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()

    /** Safe Browsing + URLhaus, asked in parallel. */
    fun cloudClassifier(client: OkHttpClient = okHttpClient()): UrlClassifier =
        CombinedCloudClassifier(
            linkedMapOf(
                SafeBrowsingClassifier.NAME to SafeBrowsingClassifier(
                    retrofit(SAFE_BROWSING_BASE_URL, client).create<SafeBrowsingApi>(),
                    BuildConfig.SAFE_BROWSING_KEY,
                ),
                UrlhausClassifier.NAME to UrlhausClassifier(
                    retrofit(URLHAUS_BASE_URL, client).create<UrlhausApi>(),
                    BuildConfig.URLHAUS_KEY,
                ),
            ),
        )
}
