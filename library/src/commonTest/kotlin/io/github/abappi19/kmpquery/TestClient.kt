package io.github.abappi19.kmpquery

import kotlinx.coroutines.test.TestScope

/** A client running on the test's virtual time. */
internal fun TestScope.testClient(defaults: QueryOptions = QueryOptions()) =
    QueryClient(defaults, backgroundScope) { testScheduler.currentTime }
