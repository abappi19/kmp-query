package io.github.abappi19.kmpquery

import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope

/** A client running on the test's virtual time. */
internal fun TestScope.testClient(defaults: QueryOptions = QueryOptions()) =
    QueryClient(defaults, backgroundScope) { testScheduler.currentTime }

/** Collects the query's state in the background, which makes it active like a mounted observer. */
internal fun TestScope.watch(query: Query<*>) = backgroundScope.launch { query.state.collect {} }
