@file:Suppress("FunctionName")

package io.github.lamba92.kotlin.document.store.tests

import io.github.lamba92.kotlin.document.store.core.Selectable
import io.github.lamba92.kotlin.document.store.core.find
import io.github.lamba92.kotlin.document.store.core.getObjectCollection
import io.github.lamba92.kotlin.document.store.core.removeWhere
import io.github.lamba92.kotlin.document.store.core.updateWhere
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestResult
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Serializable
public data class SelectableAddress(
    val city: String,
    val zip: Int,
)

@Serializable
public data class SelectableItem(
    val label: String,
)

@Selectable
@Serializable
public data class SelectableUser(
    val name: String,
    @SerialName("nick")
    val alias: String,
    val address: SelectableAddress,
    val tags: List<String>,
    val items: List<SelectableItem>,
)

public abstract class AbstractSelectorTests(
    store: DataStoreProvider,
) : BaseTest(store) {
    @Test
    public fun generatedSelectorsWorkForQueriesUpdatesAndDeletes(): TestResult =
        runDatabaseTest("ksp_selectors_test") { db ->
            val collection = db.getObjectCollection<SelectableUser>("users")
            collection.createIndex(SelectableUser.selectors.name)

            val initial =
                SelectableUser(
                    name = "Mario",
                    alias = "red",
                    address = SelectableAddress(city = "Toad Town", zip = 100),
                    tags = listOf("plumber", "hero"),
                    items = listOf(SelectableItem("mushroom")),
                )
            collection.insert(initial)

            val found = collection.find(SelectableUser.selectors.address.city, "Toad Town").toList()
            assertEquals(listOf(initial), found)

            val updated =
                collection.updateWhere(
                    selector = SelectableUser.selectors.items[0].label,
                    value = "mushroom",
                ) { user ->
                    user.copy(alias = "super-red")
                }
            assertTrue(updated)

            val afterUpdate = collection.find(SelectableUser.selectors.alias, "super-red").toList()
            assertEquals(1, afterUpdate.size)

            val removed = collection.removeWhere(SelectableUser.selectors.tags[1], "hero")
            assertTrue(removed)
            assertEquals(0L, collection.size())
        }
}
