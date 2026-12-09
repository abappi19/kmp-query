package io.github.abappi19.kmpquery.sample.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.abappi19.kmpquery.compose.LocalQueryClient
import io.github.abappi19.kmpquery.compose.rememberIsFetching
import io.github.abappi19.kmpquery.compose.rememberIsMutating
import io.github.abappi19.kmpquery.compose.rememberMutation
import io.github.abappi19.kmpquery.compose.rememberQuery
import io.github.abappi19.kmpquery.keepPreviousData
import io.github.abappi19.kmpquery.sample.data.Post
import io.github.abappi19.kmpquery.sample.data.UsersApi
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import io.github.abappi19.kmpquery.sample.data.Connectivity
import io.github.abappi19.kmpquery.sample.data.PostsApi
import io.github.abappi19.kmpquery.sample.data.queryKeys
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** One section per behaviour that is easy to get wrong. */
@Composable
fun EdgeCasesScreen() {
    val client = LocalQueryClient.current
    val online by Connectivity.online.collectAsStateWithLifecycleCompat()
    val fetching = rememberIsFetching()
    val mutating = rememberIsMutating()

    Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("In flight: $fetching fetching, $mutating mutating")

        Section("Offline", "NetworkMode.Online pauses the fetch while offline and resumes it when you go back online, with no error.") {
            val q = rememberQuery(queryKeys.demo.offline) { PostsApi.get(1) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Switch(checked = !online, onCheckedChange = { Connectivity.online.value = !it })
                Text("Pretend offline")
            }
            StatusLine(q.state)
            Text("isPaused=${q.state.isPaused}  data=${q.state.data?.title?.take(30)}")
            Button(onClick = q.refetch) { Text("Refetch") }
        }

        Section("Keep previous data", "Changing the page keeps the old page on screen (isPlaceholderData) until the new one arrives.") {
            var page by remember { mutableStateOf(1) }
            val q = rememberQuery(queryKeys.posts.page(page), { placeholderData = keepPreviousData }) { PostsApi.page(page) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { page-- }, enabled = page > 1) { Text("Prev") }
                Text("Page $page")
                Button(onClick = { page++ }, enabled = page < 10) { Text("Next") }
            }
            StatusLine(q.state)
            Text("isPlaceholderData=${q.state.isPlaceholderData}  first post: ${q.state.data?.firstOrNull()?.title?.take(30)}")
        }

        Section("Failing request", "A 404 retries twice (500 ms apart) then shows the error. Previous data would stay visible.") {
            val q =
                rememberQuery(queryKeys.demo.failing, { retry = 2; retryDelay = { 500.milliseconds } }) { PostsApi.get(99_999) }
            StatusLine(q.state)
            Button(onClick = q.refetch) { Text("Try again") }
        }

        Section("Polling", "refetchInterval = 5 s while this screen is open.") {
            val q = rememberQuery(queryKeys.demo.polling, { refetchInterval = 5.seconds }) { PostsApi.get(2) }
            StatusLine(q.state)
            Text("updated at ${clock(q.state.dataUpdatedAt)} UTC, isRefetching=${q.state.isRefetching}")
        }

        Section("Disabled", "enabled = false never fetches by itself. refetch() still works.") {
            val q = rememberQuery(queryKeys.demo.manual, { enabled = false }) { PostsApi.get(3) }
            StatusLine(q.state)
            Text("data=${q.state.data?.title?.take(30)}")
            Button(onClick = q.refetch) { Text("Fetch now") }
        }

        Section("Invalidate on success", "A mutation that invalidates the polling query when it succeeds, so it refetches at once instead of waiting 5 s.") {
            val save =
                rememberMutation<String, Post>({
                    onSuccess = { _, _, _ -> client.invalidateQueries(queryKeys.demo.polling) }
                }) { title -> PostsApi.create(title) }
            Button(onClick = { save.mutate("From the sample") }) { Text("Create post, then invalidate") }
        }

        Section("Invalidate by key", "invalidateQueries refetches active matches and marks inactive ones stale. refetchQueries(onlyStale) skips fresh entries.") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { client.invalidateQueries(queryKeys.posts.all) }) { Text("Invalidate posts") }
                Button(onClick = { client.invalidateQueries(queryKeys.users.all) }) { Text("Invalidate users") }
            }
            Button(onClick = { client.refetchQueries(onlyStale = true) }) { Text("Refetch stale only") }
        }

        Section("Inspect and fetch imperatively", "getQueryState, getQueriesData and fetchQuery work outside composition.") {
            val scope = rememberCoroutineScope()
            var report by remember { mutableStateOf("") }
            Button(
                onClick = {
                    val state = client.getQueryState<Any>(queryKeys.demo.polling)
                    val posts = client.getQueriesData<Any>(queryKeys.posts.all)
                    report = "polling: ${state?.status}/${state?.fetchStatus}; ${posts.size} posts entries, ${posts.count { it.second != null }} with data"
                },
            ) { Text("Read the cache") }
            Button(
                onClick = {
                    scope.launch {
                        report = runCatching { client.fetchQuery(queryKeys.users.detail(1)) { UsersApi.get(1) }.name }
                            .fold({ "fetchQuery returned $it" }, { "fetchQuery failed: ${it.message}" })
                    }
                },
            ) { Text("fetchQuery user 1") }
            if (report.isNotEmpty()) Text(report)
        }

        Section("Cache controls", "Act on many queries at once, by key prefix.") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { client.invalidateQueries() }) { Text("Invalidate all") }
                Button(onClick = { client.cancelQueries() }) { Text("Cancel running") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { client.resetQueries(queryKeys.demo.all) }) { Text("Reset demo") }
                Button(onClick = { client.removeQueries(queryKeys.posts.all) }) { Text("Remove posts") }
            }
        }
    }
}

private fun clock(epochMillis: Long): String {
    if (epochMillis == 0L) return "--:--:--"
    val s = epochMillis / 1000 % 86_400
    fun two(n: Long) = n.toString().padStart(2, '0')
    return "${two(s / 3600)}:${two(s / 60 % 60)}:${two(s % 60)}"
}
