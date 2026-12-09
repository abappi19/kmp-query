package io.github.abappi19.kmpquery.sample.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.abappi19.kmpquery.compose.rememberQuery
import io.github.abappi19.kmpquery.sample.data.Post
import io.github.abappi19.kmpquery.sample.data.PostsApi
import io.github.abappi19.kmpquery.sample.data.queryKeys
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Two edge cases: `initialData` shows the post from the list at once while the fresh copy loads, and the comments
 * are a dependent query, composed only after the post query has succeeded.
 */
@Composable
fun PostDetailScreen(
    post: Post,
    onBack: () -> Unit,
) {
    val detail = rememberQuery(queryKeys.posts.detail(post.id), { initialData = { post }; staleTime = 30.seconds }) { PostsApi.get(post.id) }
    val shown = detail.state.data ?: post

    Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onBack) { Text("Back") }
        StatusLine(detail.state)
        Text(shown.title, style = MaterialTheme.typography.titleMedium)
        Text(shown.body)
        if (detail.state.isSuccess && !detail.state.isFetching) Comments(post.id) else Text("Comments wait for the post to load.")
    }
}

@Composable
private fun Comments(postId: Int) {
    val comments = rememberQuery(queryKeys.posts.comments(postId), { staleTime = 1.minutes }) { PostsApi.comments(postId) }
    Section("Comments (dependent query)") {
        StatusLine(comments.state)
        comments.state.data.orEmpty().forEach {
            Text("${it.name} (${it.email})", style = MaterialTheme.typography.labelMedium)
            Text(it.body, style = MaterialTheme.typography.bodySmall)
        }
    }
}
