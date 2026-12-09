package io.github.abappi19.kmpquery

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ClientHelpersTest {
    @Test
    fun `getQueriesData and setQueriesData work on existing entries`() =
        runTest {
            val client = testClient()
            client.setQueryData(queryKey("todos", 1), 1)
            client.setQueryData(queryKey("todos", 2), 2)
            client.setQueryData(queryKey("posts"), 9)
            client.setQueriesData<Int>(queryKey("todos")) { (it ?: 0) * 10 }
            assertEquals(
                setOf(queryKey("todos", 1) to 10, queryKey("todos", 2) to 20),
                client.getQueriesData<Int>(queryKey("todos")).toSet(),
            )
            assertEquals(9, client.getQueryData<Int>(queryKey("posts")))
        }

    @Test
    fun `isFetching counts running fetches`() =
        runTest {
            val client = testClient()
            client.query(queryKey("a")) {
                delay(100)
                1
            }
            client.query(queryKey("b")) {
                delay(100)
                1
            }
            assertEquals(2, client.isFetching())
            assertEquals(1, client.isFetching(queryKey("a")))
            testScheduler.advanceTimeBy(101)
            runCurrent()
            assertEquals(0, client.isFetching())
        }

    @Test
    fun `isFetchingFlow emits counts and does not make entries active`() =
        runTest {
            val client = testClient()
            val seen = mutableListOf<Int>()
            backgroundScope.launch { client.isFetchingFlow(queryKey("a")).collect { seen += it } }
            runCurrent()
            val q =
                client.query(queryKey("a")) {
                    delay(10)
                    1
                }
            runCurrent()
            assertEquals(0, (q.state as kotlinx.coroutines.flow.MutableStateFlow<*>).subscriptionCount.value)
            advanceTimeBy(11)
            runCurrent()
            assertEquals(listOf(0, 1, 0), seen)
        }

    @Test
    fun `query defaults apply by key prefix and the caller wins`() =
        runTest {
            val client = testClient()
            client.setQueryDefaults(queryKey("todos")) { retry = 0 }
            client.setQueryDefaults(queryKey("todos", "slow")) { retry = 5 }
            var a = 0
            var b = 0
            client.query<Int>(queryKey("todos", 1)) {
                a++
                error("x")
            }
            client.query<Int>(queryKey("todos", "slow")) {
                b++
                error("x")
            }
            testScheduler.advanceTimeBy(120_000)
            runCurrent()
            assertEquals(1, a)
            assertEquals(6, b)
            var c = 0
            client.query<Int>(queryKey("todos", 2), { retry = 1 }) {
                c++
                error("x")
            }
            testScheduler.advanceTimeBy(120_000)
            runCurrent()
            assertEquals(2, c)
        }

    @Test
    fun `mutation defaults apply by key`() =
        runTest {
            val client = testClient()
            client.setMutationDefaults<Unit, Unit>(queryKey("save")) { retry = 1 }
            var calls = 0
            val m =
                client.mutation<Unit, Unit>({ mutationKey = queryKey("save", 1) }) {
                    calls++
                    error("x")
                }
            m.mutate(Unit)
            testScheduler.advanceTimeBy(10_000)
            runCurrent()
            assertEquals(2, calls)
        }
}
