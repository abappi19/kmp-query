package io.github.abappi19.kmpquery

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private object Keys : KeyGroup() {
    val todos by key()
    val auth by group(::Auth)

    class Auth(
        prefix: QueryKey,
    ) : KeyGroup(prefix) {
        val me by key()
        val user by keyWith<String>()

        fun posts(
            id: String,
            page: Int,
        ) = keyOf("posts", id, page)
    }
}

class KeyGroupTest {
    @Test
    fun `property names become key parts`() {
        assertEquals(queryKey("todos"), Keys.todos)
        assertEquals(queryKey("auth"), Keys.auth.all)
        assertEquals(queryKey("auth", "me"), Keys.auth.me)
    }

    @Test
    fun `keys with arguments`() {
        assertEquals(queryKey("auth", "user", "42"), Keys.auth.user("42"))
        assertEquals(queryKey("auth", "posts", "42", 2), Keys.auth.posts("42", 2))
    }

    @Test
    fun `the group key is a prefix of its keys`() {
        assertTrue(Keys.auth.me.startsWith(Keys.auth.all))
        assertTrue(Keys.auth.user("1").startsWith(Keys.auth.all))
        assertTrue(!Keys.todos.startsWith(Keys.auth.all))
    }
}
