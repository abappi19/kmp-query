package io.github.abappi19.kmpquery

import kotlin.properties.PropertyDelegateProvider
import kotlin.properties.ReadOnlyProperty

/**
 * Declares the app's query keys once so the IDE can suggest them (TanStack's "query key factory").
 * The property name becomes the key part, so there are no strings to repeat or misspell:
 *
 * ```
 * object queryKeys : KeyGroup() {
 *     val auth by group(::AuthKeys)
 *     val todos by key()
 * }
 *
 * class AuthKeys(prefix: QueryKey) : KeyGroup(prefix) {
 *     val me by key()                           // queryKeys.auth.me       = ["auth", "me"]
 *     val user by keyWith<String>()             // queryKeys.auth.user(id) = ["auth", "user", id]
 *     fun posts(id: String, page: Int) = keyOf("posts", id, page)
 * }
 *
 * client.query(queryKeys.auth.me) { ... }
 * client.invalidateQueries(queryKeys.auth.all)  // everything under "auth"
 * ```
 */
public open class KeyGroup(
    /** The key every key in this group starts with: `queryKeys.auth.all` is `["auth"]`. */
    public val all: QueryKey = QueryKey(emptyList()),
) {
    /** A key made of this group's prefix plus [parts], for keys that take several arguments. */
    protected fun keyOf(vararg parts: Any?): QueryKey = QueryKey(all.parts + parts)

    /** `val name by key()` is this group's prefix plus the property name. */
    protected fun key(vararg extra: Any?): PropertyDelegateProvider<KeyGroup, ReadOnlyProperty<KeyGroup, QueryKey>> =
        PropertyDelegateProvider { _, property ->
            val key = keyOf(property.name, *extra)
            ReadOnlyProperty { _, _ -> key }
        }

    /** `val name by keyWith<String>()` gives `name(arg)`, the prefix plus the property name plus the argument. */
    protected fun <A> keyWith(): PropertyDelegateProvider<KeyGroup, ReadOnlyProperty<KeyGroup, (A) -> QueryKey>> =
        PropertyDelegateProvider { _, property ->
            val make: (A) -> QueryKey = { arg -> keyOf(property.name, arg) }
            ReadOnlyProperty { _, _ -> make }
        }

    /** `val name by group(::NameKeys)` is a child group whose keys all start with this prefix plus the property name. */
    protected fun <G : KeyGroup> group(
        build: (QueryKey) -> G,
    ): PropertyDelegateProvider<KeyGroup, ReadOnlyProperty<KeyGroup, G>> =
        PropertyDelegateProvider { _, property ->
            val nested = build(keyOf(property.name))
            ReadOnlyProperty { _, _ -> nested }
        }
}
