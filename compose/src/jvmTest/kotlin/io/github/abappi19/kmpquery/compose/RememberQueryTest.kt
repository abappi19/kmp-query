package io.github.abappi19.kmpquery.compose

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.abappi19.kmpquery.QueryClient
import io.github.abappi19.kmpquery.queryKey
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours

/** The UI test host provides no lifecycle; a real window does. */
private val resumed =
    object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

@Composable
private fun Host(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalLifecycleOwner provides resumed, content = content)

@OptIn(ExperimentalTestApi::class)
class RememberQueryTest {
    @Test
    fun `shows loading then the data and two readers share one fetch`() =
        runComposeUiTest {
            val client = QueryClient()
            val calls = AtomicInteger()
            setContent {
                Host {
                    CompositionLocalProvider(LocalQueryClient provides client) {
                        val a =
                            rememberQuery(queryKey("a"), { staleTime = 1.hours }) {
                                calls.incrementAndGet()
                                "hello"
                            }
                        val b =
                            rememberQuery(queryKey("a"), { staleTime = 1.hours }) {
                                calls.incrementAndGet()
                                "hello"
                            }
                        BasicText(if (a.state.isPending) "loading" else "A:${a.state.data}")
                        BasicText(if (b.state.isPending) "loading" else "B:${b.state.data}")
                    }
                }
            }
            waitUntilExactlyOneExists(hasText("A:hello"))
            onNodeWithText("B:hello").assertExists()
            assertEquals(1, calls.get())
            client.close()
        }

    @Test
    fun `a new key fetches the new data`() =
        runComposeUiTest {
            val client = QueryClient()
            var id by mutableStateOf(1)
            setContent {
                Host {
                    val q = client.rememberQuery(queryKey("user", id)) { "user$id" }
                    BasicText(q.state.data ?: "loading")
                }
            }
            waitUntilExactlyOneExists(hasText("user1"))
            id = 2
            waitUntilExactlyOneExists(hasText("user2"))
            client.close()
        }

    @Test
    fun `rememberMutation runs and reports its state`() =
        runComposeUiTest {
            val client = QueryClient()
            lateinit var run: () -> Unit
            setContent {
                val m = client.rememberMutation<String, String> { "saved $it" }
                run = { m.mutate("x") }
                val s by m.state.collectAsState()
                BasicText(s.data ?: s.status.name)
            }
            onNodeWithText("Idle").assertExists()
            run()
            waitUntilExactlyOneExists(hasText("saved x"))
            client.close()
        }

    @Test
    fun `rememberIsFetching follows running fetches`() =
        runComposeUiTest {
            val client = QueryClient()
            val gate = kotlinx.coroutines.CompletableDeferred<String>()
            setContent {
                Host {
                    CompositionLocalProvider(LocalQueryClient provides client) {
                        rememberQuery(queryKey("a")) { gate.await() }
                        BasicText("fetching ${rememberIsFetching()}")
                    }
                }
            }
            waitUntilExactlyOneExists(hasText("fetching 1"))
            gate.complete("done")
            waitUntilExactlyOneExists(hasText("fetching 0"))
            client.close()
        }

    @Test
    fun `keepPreviousData shows the old key's data until the new key loads`() =
        runComposeUiTest {
            val client = QueryClient()
            val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
            var id by mutableStateOf(1)
            setContent {
                Host {
                    val q =
                        client.rememberQuery(queryKey("page", id), {
                            placeholderData =
                                io.github.abappi19.kmpquery.keepPreviousData
                        }) {
                            if (id == 2) gate.await()
                            "page$id"
                        }
                    BasicText("${q.state.data} placeholder=${q.state.isPlaceholderData}")
                }
            }
            waitUntilExactlyOneExists(hasText("page1 placeholder=false"))
            id = 2
            waitUntilExactlyOneExists(hasText("page1 placeholder=true"))
            gate.complete(Unit)
            waitUntilExactlyOneExists(hasText("page2 placeholder=false"))
            client.close()
        }
}
