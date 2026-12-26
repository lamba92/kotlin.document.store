package io.github.lamba92.kotlin.document.store.tests.stores.mvstore

import io.github.lamba92.kotlin.document.store.core.Selectable
import io.github.lamba92.kotlin.document.store.core.Selector
import io.github.lamba92.kotlin.document.store.core.find
import io.github.lamba92.kotlin.document.store.core.getObjectCollection
import io.github.lamba92.kotlin.document.store.tests.BaseTest
import io.github.lamba92.kotlin.document.store.tests.TestUser
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestResult
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals

@Selectable
@Serializable
public data class SelectableTeam(
    val title: String,
    @Selectable(with = ExternalTestUserSelectors::class)
    val lead: TestUser,
)

@Selector(forClass = TestUser::class)
public object ExternalTestUserSelectors

public class SelectorKspTests : BaseTest(MVDataStoreProvider) {
    @Test
    public fun externalSelectorAnnotationGeneratesSelectorsForDependencyClass(): TestResult =
        runDatabaseTest("ksp_external_selector_test") { db ->
            val collection = db.getObjectCollection<TestUser>("ext_users")
            val inserted = collection.insert(TestUser.Mario)
            val found = collection.find(ExternalTestUserSelectors.selectors.name, TestUser.Mario.name).toList()
            assertEquals(listOf(inserted), found)
        }

    @Test
    public fun selectableWithPropertyOverrideUsesExternalSelector(): TestResult =
        runDatabaseTest("ksp_selectable_with_test") { db ->
            val collection = db.getObjectCollection<SelectableTeam>("teams")
            val inserted = collection.insert(SelectableTeam(title = "Mushroom", lead = TestUser.Mario))
            val found = collection.find(SelectableTeam.selectors.lead.name, TestUser.Mario.name).toList()
            assertEquals(listOf(inserted), found)
        }
}
