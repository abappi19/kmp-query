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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.abappi19.kmpquery.compose.LocalQueryClient
import io.github.abappi19.kmpquery.compose.rememberQuery
import io.github.abappi19.kmpquery.sample.data.Connectivity
import io.github.abappi19.kmpquery.sample.data.PostsApi
import io.github.abappi19.kmpquery.sample.data.queryKeys
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** One section per behaviour that is easy to get wrong. */
@Composable
fun EdgeCasesScreen() {
    val client = LocalQueryClient.current
    val online by Connectivity.online.collectAsStateWithLifecycleCompat()
    var fetching by remember { mutableIntStateOf(0) }
    var mutating by remember { mutableIntStateOf(0) }
    LaunchedEffect(client) {
        while (true) {
            fetching = client.isFetching()
            mutating = client.isMutating()
            delay(250)
        }
    }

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
