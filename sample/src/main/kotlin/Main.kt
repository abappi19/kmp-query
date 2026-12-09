package sample

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import io.github.abappi19.kmpquery.Persistence
import io.github.abappi19.kmpquery.QueryClient
import io.github.abappi19.kmpquery.QueryOptions
import io.github.abappi19.kmpquery.QueryPersistor
import io.github.abappi19.kmpquery.compose.LocalQueryClient
import io.github.abappi19.kmpquery.compose.rememberMutation
import io.github.abappi19.kmpquery.compose.rememberQuery
import io.github.abappi19.kmpquery.persist
import io.github.abappi19.kmpquery.queryKey
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import java.io.File
import kotlin.time.Duration.Companion.seconds

@Serializable
data class Todo(
    val id: Int,
    val title: String,
)

/** A fake server: slow, and it fails every third call so retries and errors are visible. */
object Api {
    private val todos = mutableListOf(Todo(1, "Read the README"), Todo(2, "Try offline"))
    private var calls = 0

    suspend fun list(): List<Todo> {
        delay(800)
        if (++calls % 3 == 0) error("Server hiccup")
        return todos.toList()
    }

    suspend fun add(title: String): Todo {
        delay(500)
        return Todo(todos.size + 1, title).also { todos += it }
    }
}

/** Keeps stored data in files, which is all a [QueryPersistor] has to do. Use your own storage library the same way. */
class FilePersistor(
    private val dir: File,
) : QueryPersistor {
    private fun file(key: String) = File(dir, key.hashCode().toString())

    override suspend fun getItem(key: String) = file(key).takeIf { it.exists() }?.readText()

    override suspend fun setItem(
        key: String,
        value: String,
    ) {
        dir.mkdirs()
        file(key).writeText(value)
    }

    override suspend fun removeItem(key: String) {
        file(key).delete()
    }
}

val client =
    QueryClient(
        defaultOptions = QueryOptions(staleTime = 5.seconds),
        persistence =
            Persistence(
                FilePersistor(File(System.getProperty("java.io.tmpdir"), "kmp-query-sample")),
                buster = "v1",
            ),
    )

fun main() =
    application {
        Window(onCloseRequest = ::exitApplication, title = "KMP Query sample") {
            MaterialTheme {
                CompositionLocalProvider(LocalQueryClient provides client) { Todos() }
            }
        }
    }

@androidx.compose.runtime.Composable
fun Todos() {
    val todos = rememberQuery(queryKey("todos"), { persist<List<Todo>>() }) { Api.list() }
    val add =
        rememberMutation<String, Todo>({
            onMutate = { title ->
                val before = client.getQueryData<List<Todo>>(queryKey("todos"))
                client.setQueryData(queryKey("todos"), before.orEmpty() + Todo(-1, "$title (saving)"))
                before
            }
            @Suppress("UNCHECKED_CAST")
            onError = { _, _, before -> client.setQueryData(queryKey("todos"), before as List<Todo>?) }
            onSettled = { _, _, _, _ -> client.invalidateQueries(queryKey("todos")) }
        }) { title -> Api.add(title) }
    val s = todos.state

    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("status=${s.status}  fetchStatus=${s.fetchStatus}", style = MaterialTheme.typography.labelMedium)
        if (s.isPending) Text("Loading...")
        s.error?.let { Text("Error: ${it.message} (showing the last data)") }
        s.data.orEmpty().forEach { Text("• ${it.title}") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = todos.refetch) { Text("Refetch") }
            Button(onClick = { add.mutate("New todo ${System.currentTimeMillis() % 1000}") }) { Text("Add todo") }
        }
    }
}
