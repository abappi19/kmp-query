package io.github.abappi19.kmpquery.sample.data

import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.serialization.Serializable

@Serializable
data class Company(val name: String)

@Serializable
data class User(
    val id: Int,
    val name: String,
    val username: String,
    val email: String,
    val phone: String = "",
    val website: String = "",
    val company: Company? = null,
)

object UsersApi {
    suspend fun list(): List<User> = http.get("$BASE_URL/users").body()

    suspend fun get(id: Int): User = http.get("$BASE_URL/users/$id").body()
}
