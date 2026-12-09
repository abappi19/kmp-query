package io.github.abappi19.kmpquery

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.hours

class FetchQueryTest {
    @Test
    fun `fetchQuery returns the data and reuses fresh data`() =
        runTest {
            val client = testClient()
            var calls = 0
            val opts: QueryOptions.() -> Unit = { staleTime = 1.hours }
            assertEquals(1, client.fetchQuery(queryKey("a"), opts) { ++calls })
            assertEquals(1, client.fetchQuery(queryKey("a"), opts) { ++calls })
            assertEquals(1, calls)
        }

    @Test
    fun `fetchQuery throws the error after retries and works when disabled`() =
        runTest {
            val client = testClient()
            val e =
                assertFailsWith<IllegalStateException> {
                    client.fetchQuery<Int>(queryKey("bad"), {
                        retry = 0
                        enabled = false
                    }) { error("nope") }
                }
            assertEquals("nope", e.message)
        }

    @Test
    fun `prefetchQuery swallows errors and fills the cache`() =
        runTest {
            val client = testClient()
            client.prefetchQuery<Int>(queryKey("bad"), { retry = 0 }) { error("nope") }
            client.prefetchQuery(queryKey("good")) { 7 }
            assertEquals(7, client.getQueryData<Int>(queryKey("good")))
        }
}
