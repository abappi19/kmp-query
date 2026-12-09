package io.github.abappi19.kmpquery.compose

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.abappi19.kmpquery.QueryClient
import io.github.abappi19.kmpquery.queryKey
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class QueryClientProviderTest {
    private fun owner(state: Lifecycle.State) =
        object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = state }
        }

    @Test
    fun `children read the provided client`() =
        runComposeUiTest {
            val client = QueryClient()
            setContent {
                CompositionLocalProvider(LocalLifecycleOwner provides owner(Lifecycle.State.RESUMED)) {
                    QueryClientProvider(client) {
                        val q = rememberQuery(queryKey("a")) { "from provider" }
                        BasicText(q.state.data ?: "loading")
                    }
                }
            }
            waitUntilExactlyOneExists(
                androidx.compose.ui.test
                    .hasText("from provider"),
            )
            client.close()
        }

    @Test
    fun `coming back online refetches a stale active query`() =
        runComposeUiTest {
            val client = QueryClient()
            val calls = AtomicInteger()
            val online = MutableStateFlow(true)
            setContent {
                CompositionLocalProvider(LocalLifecycleOwner provides owner(Lifecycle.State.RESUMED)) {
                    QueryClientProvider(client, online) {
                        val q = rememberQuery(queryKey("a")) { calls.incrementAndGet() }
                        BasicText("n=${q.state.data}")
                    }
                }
            }
            waitUntil { calls.get() >= 1 }
            val before = calls.get()
            online.value = false
            online.value = true
            waitUntil { calls.get() > before }
            client.close()
        }

    @Test
    fun `resuming refetches a stale active query`() =
        runComposeUiTest {
            val client = QueryClient()
            val calls = AtomicInteger()
            val lifecycle = owner(Lifecycle.State.STARTED)
            setContent {
                CompositionLocalProvider(LocalLifecycleOwner provides lifecycle) {
                    QueryClientProvider(client) {
                        val q = rememberQuery(queryKey("a")) { calls.incrementAndGet() }
                        BasicText("n=${q.state.data}")
                    }
                }
            }
            waitUntil { calls.get() == 1 }
            runOnUiThread { (lifecycle.lifecycle as LifecycleRegistry).currentState = Lifecycle.State.RESUMED }
            waitUntil { calls.get() == 2 }
            assertEquals(2, calls.get())
            client.close()
        }
}
