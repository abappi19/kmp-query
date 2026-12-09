package io.github.abappi19.kmpquery

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class QueryKeyTest {
    @Test
    fun `equal parts make equal keys`() = assertEquals(queryKey("todos", 1), queryKey("todos", 1))

    @Test
    fun `parts are not joined into a string`() {
        assertNotEquals(queryKey("a:b"), queryKey("a", "b"))
        assertNotEquals(queryKey(1), queryKey("1"))
    }

    @Test
    fun `startsWith matches a prefix only`() {
        assertTrue(queryKey("todos", 1).startsWith(queryKey("todos")))
        assertFalse(queryKey("todos").startsWith(queryKey("todos", 1)))
        assertFalse(queryKey("posts", 1).startsWith(queryKey("todos")))
    }
}
