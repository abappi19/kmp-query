package io.github.abappi19.kmpquery

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class StructuralSharingTest {
    data class Item(
        val id: Int,
    )

    private fun TestScope.refetchTwice(options: QueryOptions.() -> Unit): Triple<Item?, Item?, Int> {
        val client = testClient()
        var calls = 0
        val q =
            client.query(queryKey("a"), options) {
                calls++
                Item(1)
            }
        watch(q)
        runCurrent()
        val first = q.state.value.data
        advanceTimeBy(1) // a new dataUpdatedAt, or StateFlow keeps the equal old state
        client.invalidateQueries(queryKey("a"))
        runCurrent()
        return Triple(first, q.state.value.data, calls)
    }

    @Test
    fun `an equal refetch keeps the old instance`() =
        runTest {
            val (first, second, calls) = refetchTwice { }
            assertEquals(2, calls)
            assertSame(first, second)
        }

    @Test
    fun `it can be turned off`() =
        runTest {
            val (first, second, calls) = refetchTwice { structuralSharing = false }
            assertEquals(2, calls)
            assertNotSame(first, second)
        }
}
