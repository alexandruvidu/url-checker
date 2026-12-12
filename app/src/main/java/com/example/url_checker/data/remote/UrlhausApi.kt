package com.example.url_checker.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.Header
import retrofit2.http.POST

/** abuse.ch URLhaus API. Base URL: https://urlhaus-api.abuse.ch/ */
interface UrlhausApi {
    @FormUrlEncoded
    @POST("v1/url/")
    suspend fun lookupUrl(
        @Header("Auth-Key") authKey: String,
        @Field("url") url: String,
    ): UrlhausResponse
}

/** `query_status` is "ok" when the URL is listed (then [threat] says what it is) and "no_results" when not. */
@Serializable
data class UrlhausResponse(
    @SerialName("query_status") val queryStatus: String,
    val threat: String? = null,
)
