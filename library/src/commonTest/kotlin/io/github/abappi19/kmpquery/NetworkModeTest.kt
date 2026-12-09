package io.github.abappi19.kmpquery

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private fun TestScope.offlineClient(online: MutableStateFlow<Boolean>) =
    QueryClient(QueryOptions(), backgroundScope, null, online) { testScheduler.currentTime }

class NetworkModeTest {
    @Test
    fun `online mode pauses while offline and runs when back`() =
        runTest {
            val online = MutableStateFlow(false)
            var calls = 0
            val q = offlineClient(online).query(queryKey("a")) { ++calls }
            runCurrent()
            assertTrue(q.state.value.isPaused)
            assertEquals(0, calls)
            online.value = true
            runCurrent()
            assertEquals(1, q.state.value.data)
            assertEquals(FetchStatus.Idle, q.state.value.fetchStatus)
        }

    @Test
    fun `always mode ignores the network and offlineFirst runs the first attempt`() =
        runTest {
            val online = MutableStateFlow(false)
            val client = offlineClient(online)
            val always = client.query(queryKey("a"), { networkMode = NetworkMode.Always }) { 1 }
            val first =
                client.query(queryKey("b"), {
                    networkMode = NetworkMode.OfflineFirst
                    retry = 0
                }) { 2 }
            runCurrent()
            assertEquals(1, always.state.value.data)
            assertEquals(2, first.state.value.data)
        }

    @Test
    fun `retries pause while offline`() =
        runTest {
            val online = MutableStateFlow(true)
            var calls = 0
            val q =
                offlineClient(online).query(queryKey("a")) {
                    if (++calls == 1) {
                        online.value = false
                        error("dropped")
                    }
                    calls
                }
            advanceTimeBy(5_000)
            runCurrent()
            assertTrue(q.state.value.isPaused)
            assertEquals(1, calls)
            online.value = true
            runCurrent()
            assertEquals(2, q.state.value.data)
        }

    @Test
    fun `a mutation waits for the network`() =
        runTest {
            val online = MutableStateFlow(false)
            var calls = 0
            val m = offlineClient(online).mutation<Unit, Unit> { calls++ }
            m.mutate(Unit)
            runCurrent()
            assertEquals(0, calls)
            assertTrue(m.state.value.isPending)
            online.value = true
            runCurrent()
            assertEquals(1, calls)
        }

    @Test
    fun `isRestoring is true while stored data loads`() =
        runTest {
            val slow =
                object : QueryPersistor {
                    override suspend fun getItem(key: String): String? {
                        delay(100)
                        return null
                    }

                    override suspend fun setItem(
                        key: String,
                        value: String,
                    ) {}

                    override suspend fun removeItem(key: String) {}
                }
            val client = QueryClient(QueryOptions(), backgroundScope, Persistence(slow)) { testScheduler.currentTime }
            val q = client.query(queryKey("a"), { persist<Int>() }) { 1 }
            runCurrent()
            assertTrue(q.state.value.isRestoring)
            advanceTimeBy(101)
            runCurrent()
            assertEquals(false, q.state.value.isRestoring)
            assertEquals(1, q.state.value.data)
        }
}
