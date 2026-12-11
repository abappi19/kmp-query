package dev.axonpack.kmpquery.compose

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.waitUntilExactlyOneExists
import dev.axonpack.kmpquery.InfiniteOptions
import dev.axonpack.kmpquery.QueryClient
import dev.axonpack.kmpquery.keepPreviousData
import dev.axonpack.kmpquery.queryKey
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class RememberInfiniteQueryTest {
    @Test
    fun `collectState keeps the previous key's pages until the new key loads`() =
        runComposeUiTest {
            val client = QueryClient()
            val gate = CompletableDeferred<Unit>()
            var id by mutableStateOf(1)
            setContent {
                Host {
                    val query =
                        client.rememberInfiniteQuery(
                            queryKey("pages", id),
                            InfiniteOptions<String, Int>(1, { _, _, _, _ -> null }),
                            { placeholderData = keepPreviousData },
                        ) {
                            if (id == 2) gate.await()
                            "k$id-p$it"
                        }
                    val state by query.collectState()
                    BasicText("${state.data?.pages} placeholder=${state.isPlaceholderData}")
                }
            }
            waitUntilExactlyOneExists(hasText("[k1-p1] placeholder=false"))
            id = 2
            waitUntilExactlyOneExists(hasText("[k1-p1] placeholder=true"))
            assertNull(client.getQueryData<Any>(queryKey("pages", 2)))
            gate.complete(Unit)
            waitUntilExactlyOneExists(hasText("[k2-p1] placeholder=false"))
            assertEquals(
                listOf("k2-p1"),
                client.getQueryData<dev.axonpack.kmpquery.InfiniteData<String, Int>>(queryKey("pages", 2))?.pages,
            )
            client.close()
        }
}
