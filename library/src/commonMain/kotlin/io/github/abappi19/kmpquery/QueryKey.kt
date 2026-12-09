package io.github.abappi19.kmpquery

import kotlin.jvm.JvmInline

/**
 * Identifies a query. Two keys are equal when their parts are equal, so `queryKey("todos", 1)`
 * is the same entry everywhere. Parts should be strings, numbers, booleans or data classes.
 */
@JvmInline
public value class QueryKey(
    public val parts: List<Any?>,
) {
    /** True when [prefix] is the start of this key; `queryKey("todos")` matches `queryKey("todos", 1)`. */
    public fun startsWith(prefix: QueryKey): Boolean =
        parts.size >= prefix.parts.size && prefix.parts.indices.all { parts[it] == prefix.parts[it] }
}

public fun queryKey(vararg parts: Any?): QueryKey = QueryKey(parts.toList())
