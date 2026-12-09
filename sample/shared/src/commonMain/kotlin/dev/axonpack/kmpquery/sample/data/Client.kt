package dev.axonpack.kmpquery.sample.data

import dev.axonpack.kmpquery.Persistence
import dev.axonpack.kmpquery.QueryClient
import dev.axonpack.kmpquery.QueryOptions
import kotlin.time.Duration.Companion.seconds

val queryClient =
    QueryClient(
        defaultOptions = QueryOptions(staleTime = 5.seconds, retry = 2),
        persistence = Persistence(SettingsPersistor(), buster = "v1"),
        online = Connectivity.online,
    ).apply {
        // Defaults by key prefix: every posts query is fresh for 30 s unless it says otherwise.
        setQueryDefaults(queryKeys.posts.all) { staleTime = 30.seconds }
    }
