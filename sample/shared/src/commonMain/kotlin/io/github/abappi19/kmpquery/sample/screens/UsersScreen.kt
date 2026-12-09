package io.github.abappi19.kmpquery.sample.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.abappi19.kmpquery.compose.LocalQueryClient
import io.github.abappi19.kmpquery.compose.rememberQuery
import io.github.abappi19.kmpquery.persist
import io.github.abappi19.kmpquery.sample.data.User
import io.github.abappi19.kmpquery.sample.data.UsersApi
import io.github.abappi19.kmpquery.sample.data.queryKeys
import kotlinx.coroutines.launch
import kotlin.time.Duration

/**
 * Data that rarely changes: `staleTime = INFINITE` means one request, and persistence keeps it across app starts.
 * Prefetching fills the detail entries before a row is opened.
 */
@Composable
fun UsersScreen() {
    val client = LocalQueryClient.current
    val scope = rememberCoroutineScope()
    val users = rememberQuery(queryKeys.users.list, { staleTime = Duration.INFINITE; persist<List<User>>() }) { UsersApi.list() }
    var expanded by remember { mutableStateOf<Int?>(null) }
    var prefetched by remember { mutableStateOf(0) }

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusLine(users.state)
        if (users.state.isPending && !users.state.isRestoring) Text("Loading...")
        Button(
            onClick = {
                scope.launch {
                    users.state.data.orEmpty().forEach {
                        client.prefetchQuery(queryKeys.users.detail(it.id)) { UsersApi.get(it.id) }
                        prefetched++
                    }
                }
            },
        ) { Text("Prefetch all details ($prefetched)") }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(users.state.data.orEmpty(), key = { it.id }) { user ->
                Column(Modifier.clickable { expanded = if (expanded == user.id) null else user.id }) {
                    Text(user.name, style = MaterialTheme.typography.titleSmall)
                    Text("@${user.username}", style = MaterialTheme.typography.bodySmall)
                    if (expanded == user.id) UserDetail(user)
                }
            }
        }
    }
}

@Composable
private fun UserDetail(user: User) {
    // Prefetched entries are fresh, so opening a row shows them without a request.
    val detail = rememberQuery(queryKeys.users.detail(user.id), { initialData = { user }; staleTime = Duration.INFINITE }) { UsersApi.get(user.id) }
    val u = detail.state.data ?: user
    Column(Modifier.padding(start = 12.dp)) {
        StatusLine(detail.state)
        Text("${u.email}  ${u.phone}")
        Text("${u.website}  ${u.company?.name.orEmpty()}")
    }
}
