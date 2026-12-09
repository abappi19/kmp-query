package io.github.abappi19.kmpquery

import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class MutationTest {
    @Test
    fun `success runs onSuccess then onSettled`() =
        runTest {
            val log = mutableListOf<String>()
            val m =
                testClient().mutation<Int, String>({
                    onSuccess = { d, v, _ -> log += "success $d $v" }
                    onSettled = { d, e, v, _ -> log += "settled $d $e $v" }
                }) { "n$it" }
            assertEquals(MutationStatus.Idle, m.state.value.status)

            assertEquals("n1", m.mutateAsync(1))
            assertEquals(MutationStatus.Success, m.state.value.status)
            assertTrue(m.state.value.isSuccess)
            assertEquals(listOf("success n1 1", "settled n1 null 1"), log)
        }

    @Test
    fun `error runs onError and rethrows`() =
        runTest {
            var seen: Throwable? = null
            val m = testClient().mutation<Unit, Unit>({ onError = { e, _, _ -> seen = e } }) { error("no") }
            assertFailsWith<IllegalStateException> { m.mutateAsync(Unit) }
            assertEquals(MutationStatus.Error, m.state.value.status)
            assertEquals("no", seen?.message)
        }

    @Test
    fun `mutate invalidates queries from onSuccess`() =
        runTest {
            val client = testClient()
            var calls = 0
            watch(client.query(queryKey("todos")) { ++calls })
            runCurrent()
            client
                .mutation<Unit, Unit>({ onSuccess = { _, _, _ -> client.invalidateQueries(queryKey("todos")) } }) { }
                .mutate(Unit)
            runCurrent()
            assertEquals(2, calls)
        }
}
