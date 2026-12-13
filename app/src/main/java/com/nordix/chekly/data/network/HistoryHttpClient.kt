package com.nordix.chekly.data.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.api.SendingRequest
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.accept
import io.ktor.client.request.url
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

private const val DEFAULT_REQUEST_TIMEOUT_MILLIS = 10_000L
private const val CONNECT_TIMEOUT_MILLIS = 5_000L

internal fun createHistoryHttpClient(
    baseUrl: String,
    requestTimeoutMillis: Long = DEFAULT_REQUEST_TIMEOUT_MILLIS,
    tokenProvider: () -> String? = { null }
): HttpClient = HttpClient(CIO) {
    expectSuccess = false
    followRedirects = false

    defaultRequest {
        url(baseUrl)
        accept(ContentType.Application.Json)
    }

    install(ContentNegotiation) {
        json(Json { ignoreUnknownKeys = true })
    }

    install(historyAuthorization(Url(baseUrl), tokenProvider))

    install(HttpTimeout) {
        connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
        this.requestTimeoutMillis = requestTimeoutMillis
    }
}

private fun historyAuthorization(origin: Url, tokenProvider: () -> String?) =
    createClientPlugin("HistoryAuthorization") {
        on(SendingRequest) { request, _ ->
            val url = request.url.build()
            if (url.protocol == origin.protocol && url.host == origin.host && url.port == origin.port) {
                tokenProvider()?.let { token ->
                    request.headers.remove(HttpHeaders.Authorization)
                    request.headers.append(HttpHeaders.Authorization, "Bearer $token")
                }
            }
        }
    }
