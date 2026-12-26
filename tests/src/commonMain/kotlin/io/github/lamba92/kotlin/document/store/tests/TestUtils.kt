package io.github.lamba92.kotlin.document.store.tests

import io.github.lamba92.kotlin.document.store.core.KotlinDocumentStore
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

@Serializable
public data class TestUser(
    val name: String,
    val age: Int,
    val addresses: List<Address> = emptyList(),
    @SerialName(KotlinDocumentStore.ID_PROPERTY_NAME) val id: Uuid? = null,
) {
    public companion object {
        public val Mario: TestUser =
            TestUser(
                name = "mario",
                age = 20,
                addresses =
                    listOf(
                        Address("Mushroom Kingdom", 1),
                        Address("Peach's Castle", 2),
                        Address("New York", 3),
                    ),
            )
        public val Luigi: TestUser =
            TestUser(
                name = "luigi",
                age = 20,
                addresses =
                    listOf(
                        Address("Sarasaland", 1),
                        Address("Daisy's Castle", 2),
                        Address("New York", 3),
                    ),
            )

        public fun generateUsers(count: Int): Sequence<TestUser> =
            sequence {
                var counter = 0
                while (true) {
                    yield(TestUser("user$counter", counter))
                    counter++
                }
            }.take(count)
    }
}

@Serializable
public data class Address(
    val street: String,
    val number: Int,
)

internal suspend fun <T> Flow<T>.countLong(): Long {
    var i = 0L
    collect { ++i }
    return i
}
