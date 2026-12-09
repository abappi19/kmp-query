package io.github.abappi19.kmpquery.sample.data

import io.github.abappi19.kmpquery.KeyGroup
import io.github.abappi19.kmpquery.QueryKey

/** Every query key in the app. The IDE suggests them: `queryKeys.posts.detail(3)`, `queryKeys.posts.all`. */
object queryKeys : KeyGroup() {
    val todos by key()
    val posts by group(::PostKeys)
    val users by group(::UserKeys)
    val demo by group(::DemoKeys)
}

class PostKeys(prefix: QueryKey) : KeyGroup(prefix) {
    val list by key()
    val page by keyWith<Int>()
    val detail by keyWith<Int>()
    val comments by keyWith<Int>()
}

class UserKeys(prefix: QueryKey) : KeyGroup(prefix) {
    val list by key()
    val detail by keyWith<Int>()
}

/** Queries on the edge cases screen. */
class DemoKeys(prefix: QueryKey) : KeyGroup(prefix) {
    val offline by key()
    val failing by key()
    val polling by key()
    val manual by key()
}
