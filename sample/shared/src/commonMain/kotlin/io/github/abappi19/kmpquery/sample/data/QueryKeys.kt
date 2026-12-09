package io.github.abappi19.kmpquery.sample.data

import io.github.abappi19.kmpquery.KeyGroup
import io.github.abappi19.kmpquery.QueryKey

/** Every query key in the app. The IDE suggests them: `queryKeys.posts.detail(3)`, `queryKeys.posts.all`. */
object queryKeys : KeyGroup() {
    val todos by key()
    val posts by group(::Posts)
    val users by group(::Users)
    val demo by group(::Demo)

    class Posts(prefix: QueryKey) : KeyGroup(prefix) {
        val list by key()
        val page by keyWith<Int>()
        val detail by keyWith<Int>()
        val comments by keyWith<Int>()
    }

    class Users(prefix: QueryKey) : KeyGroup(prefix) {
        val list by key()
        val detail by keyWith<Int>()
    }

    /** Queries on the edge cases screen. */
    class Demo(prefix: QueryKey) : KeyGroup(prefix) {
        val offline by key()
        val failing by key()
        val polling by key()
        val manual by key()
    }
}
