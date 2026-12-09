package dev.axonpack.kmpquery.compose

import androidx.compose.runtime.staticCompositionLocalOf
import dev.axonpack.kmpquery.QueryClient

/** Provide the app's client once: `CompositionLocalProvider(LocalQueryClient provides client) { App() }`. */
public val LocalQueryClient: androidx.compose.runtime.ProvidableCompositionLocal<QueryClient> =
    staticCompositionLocalOf { error("Provide a QueryClient with LocalQueryClient") }
