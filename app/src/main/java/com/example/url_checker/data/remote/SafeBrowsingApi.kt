package com.example.url_checker.data.remote

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Query

/** Google Safe Browsing Lookup API v4. Base URL: https://safebrowsing.googleapis.com/ */
interface SafeBrowsingApi {
    @POST("v4/threatMatches:find")
    suspend fun findThreatMatches(
        @Query("key") apiKey: String,
        @Body request: ThreatMatchesRequest,
    ): ThreatMatchesResponse
}

@Serializable
data class ThreatMatchesRequest(
    val client: ClientInfo,
    val threatInfo: ThreatInfo,
)

@Serializable
data class ClientInfo(
    val clientId: String,
    val clientVersion: String,
)

@Serializable
data class ThreatInfo(
    val threatTypes: List<String>,
    val platformTypes: List<String>,
    val threatEntryTypes: List<String>,
    val threatEntries: List<ThreatEntry>,
)

@Serializable
data class ThreatEntry(val url: String)

/** `{ "matches": [...] }` when the URL is listed, `{}` when it is not. */
@Serializable
data class ThreatMatchesResponse(val matches: List<ThreatMatch> = emptyList())

@Serializable
data class ThreatMatch(val threatType: String)
