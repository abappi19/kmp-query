package io.github.abappi19.kmpquery

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours

class DataOptionsTest {
    @Test
    fun `initialData is shown at once and counts as fresh`() =
        runTest {
            var calls = 0
            val q =
                testClient().query(queryKey("a"), {
                    initialData = { "seed" }
                    staleTime = 1.hours
                }) {
                    calls++
                    "net"
                }
            runCurrent()
            assertEquals("seed", q.state.value.data)
            assertEquals(0, calls)
        }

    @Test
    fun `initialData is refetched when stale and ignored when data exists`() =
        runTest {
            val client = testClient()
            val q = client.query(queryKey("a"), { initialData = { "seed" } }) { "net" }
            runCurrent()
            assertEquals("net", q.state.value.data)
            val again =
                client.query(queryKey("a"), {
                    initialData = { "other" }
                    enabled = false
                }) { "x" }
            assertEquals("net", again.state.value.data)
        }

    @Test
    fun `a manual write wins over a fetch already running`() =
        runTest {
            val client = testClient()
            val q =
                client.query(queryKey("a")) {
                    delay(100)
                    "server"
                }
            runCurrent()
            client.setQueryData(queryKey("a"), "optimistic")
            advanceTimeBy(101)
            runCurrent()
            assertEquals("optimistic", q.state.value.data)
            assertEquals(FetchStatus.Idle, q.state.value.fetchStatus)
        }

    @Suppress("UNCHECKED_CAST")
    @Test
    fun `optimistic update rolls back on error using the onMutate context`() =
        runTest {
            val client = testClient()
            client.setQueryData(queryKey("todos"), listOf("a"))
            val m =
                client.mutation<String, Unit>({
                    onMutate = { v ->
                        val before = client.getQueryData<List<String>>(queryKey("todos"))
                        client.setQueryData(queryKey("todos"), before.orEmpty() + v)
                        before
                    }
                    onError = { _, _, ctx -> client.setQueryData(queryKey("todos"), ctx as List<String>) }
                }) { error("server said no") }
            runCatching { m.mutateAsync("b") }
            assertEquals(listOf("a"), client.getQueryData<List<String>>(queryKey("todos")))
        }
}
