package io.github.abappi19.kmpquery.sample.data

import io.github.abappi19.kmpquery.Persistence
import io.github.abappi19.kmpquery.QueryClient
import io.github.abappi19.kmpquery.QueryOptions
import kotlin.time.Duration.Companion.seconds

val queryClient =
    QueryClient(
        defaultOptions = QueryOptions(staleTime = 5.seconds, retry = 2),
        persistence = Persistence(SettingsPersistor(), buster = "v1"),
        online = Connectivity.online,
    )
