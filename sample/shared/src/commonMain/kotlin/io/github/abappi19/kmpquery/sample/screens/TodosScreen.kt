package io.github.abappi19.kmpquery.sample.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import io.github.abappi19.kmpquery.compose.LocalQueryClient
import io.github.abappi19.kmpquery.compose.rememberMutation
import io.github.abappi19.kmpquery.compose.rememberQuery
import io.github.abappi19.kmpquery.persist
import io.github.abappi19.kmpquery.sample.data.Todo
import io.github.abappi19.kmpquery.sample.data.TodosApi
import io.github.abappi19.kmpquery.sample.data.queryKeys

/** Persisted list, optimistic add and toggle with rollback. */
@Composable
fun TodosScreen() {
    val client = LocalQueryClient.current
    val todos = rememberQuery(queryKeys.todos, { persist<List<Todo>>() }) { TodosApi.list() }

    // Optimistic add. The fake API doesn't store writes, so the cache is updated from the response, not refetched.
    val add =
        rememberMutation<String, Todo>({
            onMutate = { title ->
                val before = client.getQueryData<List<Todo>>(queryKeys.todos)
                client.setQueryData(queryKeys.todos, before.orEmpty() + Todo(id = -1, title = "$title (saving)"))
                before
            }
            onSuccess = { created, _, before ->
                @Suppress("UNCHECKED_CAST")
                client.setQueryData(queryKeys.todos, (before as List<Todo>?).orEmpty() + created)
            }
            @Suppress("UNCHECKED_CAST")
            onError = { _, _, before -> client.setQueryData(queryKeys.todos, before as List<Todo>?) }
        }) { title -> TodosApi.add(title) }

    // Optimistic toggle. A todo the fake API never stored (the ones you add) fails with 404 and rolls back.
    val toggle =
        rememberMutation<Todo, Todo>({
            onMutate = { todo ->
                val before = client.getQueryData<List<Todo>>(queryKeys.todos)
                client.setQueryData(queryKeys.todos, before.orEmpty().map { if (it.id == todo.id) it.copy(completed = !it.completed) else it })
                before
            }
            @Suppress("UNCHECKED_CAST")
            onError = { _, _, before -> client.setQueryData(queryKeys.todos, before as List<Todo>?) }
        }) { todo -> TodosApi.setCompleted(todo, !todo.completed) }

    val state = todos.state
    val toggleState by toggle.state.collectAsStateWithLifecycleCompat()

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusLine(state)
        if (state.isPending && !state.isRestoring) Text("Loading...")
        toggleState.error?.let { Text("Toggle failed and was rolled back: ${it.message}") }
        LazyColumn(Modifier.weight(1f)) {
            items(state.data.orEmpty(), key = { it.id }) { todo ->
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Checkbox(checked = todo.completed, onCheckedChange = { toggle.mutate(todo) })
                    Text(todo.title)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = todos.refetch) { Text("Refetch") }
            Button(onClick = { client.setQueriesData<List<Todo>>(queryKeys.todos) { old -> old.orEmpty().map { it.copy(completed = true) } } }) {
                Text("Complete all")
            }
            Button(onClick = { add.mutate("New todo ${state.data.orEmpty().size + 1}") }) { Text("Add todo") }
        }
    }
}
