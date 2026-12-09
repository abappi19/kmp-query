package io.github.abappi19.kmpquery

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.serializer
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/**
 * Where persisted query data goes. Wrap whatever storage the app already uses (multiplatform-settings,
 * DataStore, SQLDelight, a file) in these three calls; values are JSON strings.
 */
public interface QueryPersistor {
    public suspend fun getItem(key: String): String?

    public suspend fun setItem(
        key: String,
        value: String,
    )

    public suspend fun removeItem(key: String)
}

/**
 * Turns persistence on for a [QueryClient]. A query is only stored when it opts in with [persist].
 *
 * @param buster Change it when a stored type changes shape; data saved under another value is dropped.
 * @param maxAge Stored data older than this is dropped instead of shown.
 */
public class Persistence(
    public val persistor: QueryPersistor,
    public val buster: String = "",
    public val maxAge: Duration = 24.hours,
    public val json: Json = Json,
)

/** Persist this query's data, using the serializer for [T]. Same as `serializer = serializer<T>()`. */
public inline fun <reified T> QueryOptions.persist() {
    serializer = serializer<T>()
}

@Serializable
internal class Stored(
    val buster: String,
    val updatedAt: Long,
    val data: JsonElement,
)

/** Same key parts give the same string; a part's type and length are included so `"a:b"` and `"a","b"` differ. */
internal fun QueryKey.storageKey(): String =
    "kmpquery:" +
        parts.joinToString("|") {
            val text = it.toString()
            "${it?.let { p -> p::class.simpleName }}:${text.length}:$text"
        }

/** Reads and writes one entry. Storage problems never fail a query: bad data is dropped, write errors ignored. */
internal class EntryPersister(
    private val persistence: Persistence,
    private val key: String,
    private val serializer: KSerializer<Any?>,
    private val now: () -> Long,
) {
    /** The stored data and when it was fetched, or null when there is none, it is too old or it can't be read. */
    suspend fun restore(): Pair<Any?, Long>? {
        val json = persistence.json
        try {
            val raw = persistence.persistor.getItem(key) ?: return null
            val stored = json.decodeFromString<Stored>(raw)
            val fresh =
                stored.buster == persistence.buster &&
                    now() - stored.updatedAt <= persistence.maxAge.inWholeMilliseconds
            if (!fresh) {
                persistence.persistor.removeItem(key)
                return null
            }
            return json.decodeFromJsonElement(serializer, stored.data) to stored.updatedAt
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            try {
                persistence.persistor.removeItem(key)
            } catch (_: Throwable) {
            }
            return null
        }
    }

    suspend fun remove() {
        try {
            persistence.persistor.removeItem(key)
        } catch (
            e: CancellationException,
        ) {
            throw e
        } catch (_: Throwable) {
        }
    }

    suspend fun save(
        data: Any?,
        updatedAt: Long,
    ) {
        val json = persistence.json
        try {
            val stored = Stored(persistence.buster, updatedAt, json.encodeToJsonElement(serializer, data))
            persistence.persistor.setItem(key, json.encodeToString(stored))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
        }
    }
}
