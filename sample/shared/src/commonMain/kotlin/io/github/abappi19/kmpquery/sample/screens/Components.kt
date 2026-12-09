package io.github.abappi19.kmpquery.sample.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.abappi19.kmpquery.QueryState

/** What the query is doing right now, the same fields TanStack's `useQuery` returns. */
@Composable
fun StatusLine(state: QueryState<*>) {
    Column {
        Text(
            "status=${state.status}  fetchStatus=${state.fetchStatus}",
            style = MaterialTheme.typography.labelSmall,
        )
        if (state.isRestoring) Text("Restoring from storage...", style = MaterialTheme.typography.labelSmall)
        state.error?.let {
            Text("Error: ${it.message}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun Section(
    title: String,
    hint: String? = null,
    content: @Composable () -> Unit,
) {
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HorizontalDivider()
        Text(title, style = MaterialTheme.typography.titleMedium)
        hint?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        content()
    }
}
