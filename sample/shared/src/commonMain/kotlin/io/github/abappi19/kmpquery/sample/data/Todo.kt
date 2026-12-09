package io.github.abappi19.kmpquery.sample.data

import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.Serializable

@Serializable
data class Todo(
    val userId: Int = 1,
    val id: Int,
    val title: String,
    val completed: Boolean = false,
)

@Serializable
data class NewTodo(val title: String, val userId: Int = 1, val completed: Boolean = false)

@Serializable
data class TodoPatch(val completed: Boolean)

object TodosApi {
    suspend fun list(): List<Todo> = http.get("$BASE_URL/todos") { parameter("_limit", 8) }.body()

    suspend fun add(title: String): Todo =
        http.post("$BASE_URL/todos") {
            contentType(ContentType.Application.Json)
            setBody(NewTodo(title))
        }.body()

    suspend fun setCompleted(todo: Todo, completed: Boolean): Todo =
        http.patch("$BASE_URL/todos/${todo.id}") {
            contentType(ContentType.Application.Json)
            setBody(TodoPatch(completed))
        }.body()
}
