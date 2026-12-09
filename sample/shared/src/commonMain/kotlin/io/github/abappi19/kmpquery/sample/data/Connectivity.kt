package io.github.abappi19.kmpquery.sample.data

import kotlinx.coroutines.flow.MutableStateFlow

/** A real app feeds this from its network monitor. The sample has a switch on the edge cases screen instead. */
object Connectivity {
    val online = MutableStateFlow(true)
}
