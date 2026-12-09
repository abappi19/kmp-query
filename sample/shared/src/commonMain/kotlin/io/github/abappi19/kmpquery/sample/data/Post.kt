package io.github.abappi19.kmpquery.sample.data

import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.Serializable

@Serializable
data class Post(val userId: Int, val id: Int, val title: String, val body: String)

@Serializable
data class Comment(val postId: Int, val id: Int, val name: String, val email: String, val body: String)

const val POSTS_PAGE_SIZE = 10

object PostsApi {
    /** Pages start at 1. The API has 100 posts, so page 10 is the last full page. */
    suspend fun page(page: Int): List<Post> =
        http.get("$BASE_URL/posts") {
            parameter("_page", page)
            parameter("_limit", POSTS_PAGE_SIZE)
        }.body()

    suspend fun create(title: String): Post =
        http.post("$BASE_URL/posts") {
            contentType(ContentType.Application.Json)
            setBody(Post(userId = 1, id = 0, title = title, body = "Created from the sample"))
        }.body()

    suspend fun get(id: Int): Post = http.get("$BASE_URL/posts/$id").body()

    suspend fun comments(postId: Int): List<Comment> = http.get("$BASE_URL/posts/$postId/comments").body()
}
