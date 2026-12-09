package io.github.abappi19.kmpquery.sample.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.abappi19.kmpquery.InfiniteOptions
import io.github.abappi19.kmpquery.compose.LocalQueryClient
import io.github.abappi19.kmpquery.compose.rememberInfiniteQuery
import io.github.abappi19.kmpquery.sample.data.POSTS_PAGE_SIZE
import io.github.abappi19.kmpquery.sample.data.Post
import io.github.abappi19.kmpquery.sample.data.PostsApi
import io.github.abappi19.kmpquery.sample.data.queryKeys

/** An infinite query: pages load on demand, the last page ends the list, refetch reloads every loaded page. */
@Composable
fun PostsScreen() {
    var open by remember { mutableStateOf<Post?>(null) }
    open?.let { post ->
        PostDetailScreen(post, onBack = { open = null })
        return
    }

    val posts =
        LocalQueryClient.current.rememberInfiniteQuery(
            queryKeys.posts.list,
            InfiniteOptions<List<Post>, Int>(1) { last, _, lastParam, _ ->
                if (last.size == POSTS_PAGE_SIZE && lastParam < 10) lastParam + 1 else null
            },
        ) { page -> PostsApi.page(page) }
    val state by posts.state.collectAsStateWithLifecycleCompat()
    val loadingMore by posts.isFetchingNextPage.collectAsStateWithLifecycleCompat()
    val pages = state.data?.pages.orEmpty()

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusLine(state)
        if (state.isPending) Text("Loading the first page...")
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(pages.flatten(), key = { it.id }) { post ->
                Column(Modifier.clickable { open = post }) {
                    Text(post.title, style = MaterialTheme.typography.titleSmall)
                    Text(post.body.take(80) + "...", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Text("${pages.size} page(s) loaded, hasNextPage=${posts.hasNextPage}")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = posts::fetchNextPage, enabled = posts.hasNextPage && !loadingMore) {
                Text(if (loadingMore) "Loading..." else "Load more")
            }
            Button(onClick = posts::refetch) { Text("Refetch all pages") }
        }
    }
}
