package io.github.abappi19.kmpquery

import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ClientDataTest {
    @Test
    fun `invalidateQueries refetches entries under the prefix only`() =
        runTest {
            val client = testClient()
            val calls = mutableMapOf("todos1" to 0, "todos2" to 0, "posts" to 0)

            fun hit(k: String) {
                calls[k] = calls.getValue(k) + 1
            }
            watch(
                client.query(queryKey("todos", 1)) {
                    hit("todos1")
                    1
                },
            )
            watch(
                client.query(queryKey("todos", 2)) {
                    hit("todos2")
                    2
                },
            )
            watch(
                client.query(queryKey("posts")) {
                    hit("posts")
                    3
                },
            )
            runCurrent()

            client.invalidateQueries(queryKey("todos"))
            runCurrent()
            assertEquals(mapOf("todos1" to 2, "todos2" to 2, "posts" to 1), calls)

            client.invalidateQueries()
            runCurrent()
            assertEquals(mapOf("todos1" to 3, "todos2" to 3, "posts" to 2), calls)
        }

    @Test
    fun `setQueryData and getQueryData`() =
        runTest {
            val client = testClient()
            assertNull(client.getQueryData<String>(queryKey("a")))
            client.setQueryData(queryKey("a"), "manual")
            assertEquals("manual", client.getQueryData<String>(queryKey("a")))
            val q = client.query(queryKey("a"), { staleTime = kotlin.time.Duration.INFINITE }) { "fetched" }
            runCurrent()
            assertEquals("manual", q.state.value.data) // fresh, so not refetched
        }
}
