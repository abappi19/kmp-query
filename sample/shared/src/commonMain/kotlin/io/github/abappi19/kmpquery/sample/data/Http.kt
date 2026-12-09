package io.github.abappi19.kmpquery.sample.data

import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/** https://jsonplaceholder.typicode.com is a free fake REST API. Writes are accepted but never stored. */
const val BASE_URL = "https://jsonplaceholder.typicode.com"

/** `expectSuccess` turns a 404 or 500 into an exception, which is what makes a query fail and retry. */
val http =
    HttpClient {
        expectSuccess = true
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
    }
