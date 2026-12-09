package io.github.abappi19.kmpquery.sample

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.abappi19.kmpquery.compose.QueryClientProvider
import io.github.abappi19.kmpquery.sample.data.Connectivity
import io.github.abappi19.kmpquery.sample.data.queryClient
import io.github.abappi19.kmpquery.sample.screens.EdgeCasesScreen
import io.github.abappi19.kmpquery.sample.screens.PostsScreen
import io.github.abappi19.kmpquery.sample.screens.TodosScreen
import io.github.abappi19.kmpquery.sample.screens.UsersScreen

private enum class Tab(val label: String) {
    Todos("Todos"),
    Posts("Posts"),
    Users("Users"),
    EdgeCases("Edge cases"),
}

@Composable
fun App() {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        // Refetches stale queries when the app resumes and when `Connectivity.online` flips back to true.
        QueryClientProvider(queryClient, Connectivity.online) {
            var tab by remember { mutableStateOf(Tab.Todos) }
            Scaffold(
                modifier = Modifier.safeContentPadding(),
                bottomBar = {
                    NavigationBar {
                        Tab.entries.forEach {
                            NavigationBarItem(selected = tab == it, onClick = { tab = it }, icon = {}, label = { Text(it.label) })
                        }
                    }
                },
            ) { padding ->
                Box(Modifier.padding(padding)) {
                    when (tab) {
                        Tab.Todos -> TodosScreen()
                        Tab.Posts -> PostsScreen()
                        Tab.Users -> UsersScreen()
                        Tab.EdgeCases -> EdgeCasesScreen()
                    }
                }
            }
        }
    }
}
