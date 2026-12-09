package io.github.abappi19.kmpquery

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class MutationOptionsTest {
    @Test
    fun `retry retries a failing mutation`() =
        runTest {
            var calls = 0
            val m =
                testClient().mutation<Unit, Int>({ retry = 2 }) {
                    if (++calls < 3) error("flaky")
                    calls
                }
            val r = backgroundScope.launch { m.mutateAsync(Unit) }
            advanceTimeBy(10_000)
            runCurrent()
            assertEquals(3, calls)
            assertEquals(3, m.state.value.data)
            r.cancel()
        }

    @Test
    fun `mutations in one scope run one after another`() =
        runTest {
            val log = mutableListOf<String>()
            val client = testClient()
            val m =
                client.mutation<String, Unit>({ scope = "s" }) {
                    log += "start $it"
                    delay(100)
                    log += "end $it"
                }
            m.mutate("a")
            m.mutate("b")
            advanceTimeBy(250)
            runCurrent()
            assertEquals(listOf("start a", "end a", "start b", "end b"), log)
        }

    @Test
    fun `isMutating counts pending mutations by key`() =
        runTest {
            val client = testClient()
            val m = client.mutation<Unit, Unit>({ mutationKey = queryKey("save", 1) }) { delay(100) }
            m.mutate(Unit)
            runCurrent()
            assertEquals(1, client.isMutating())
            assertEquals(1, client.isMutating(queryKey("save")))
            assertEquals(0, client.isMutating(queryKey("other")))
            advanceTimeBy(101)
            runCurrent()
            assertEquals(0, client.isMutating())
        }

    @Test
    fun `mutate calls the per-call callbacks`() =
        runTest {
            var got: String? = null
            testClient().mutation<Int, String> { "v$it" }.mutate(1, onSuccess = { got = it })
            runCurrent()
            assertEquals("v1", got)
        }
}
