@file:Suppress("FunctionName")

package io.github.lamba92.kotlin.document.store.tests

import io.github.lamba92.kotlin.document.store.core.CollectionChange
import io.github.lamba92.kotlin.document.store.core.KotlinDocumentStore
import io.github.lamba92.kotlin.document.store.core.getObjectCollection
import io.github.lamba92.kotlin.document.store.core.updateWhere
import io.github.lamba92.kotlin.document.store.tests.TestUser.Companion.Luigi
import io.github.lamba92.kotlin.document.store.tests.TestUser.Companion.Mario
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.test.TestResult
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlin.jvm.JvmInline
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

/**
 * Abstract base class for testing object collection features within a document store.
 *
 * It extends [BaseTest] and provides comprehensive tests for actions on object collections,
 * such as validating the serialization of collection types, safeguarding against improper
 * collection types (e.g., primitives or array-like structures), and handling concurrent
 * modifications.
 *
 * This class is intended to be extended for platform-specific implementations of `DataStoreProvider`.
 */
public abstract class AbstractObjectCollectionTests(
    store: DataStoreProvider,
) : BaseTest(store) {
    public companion object {
        public const val TEST_NAME_1: String = "gets_all_collection_names"
        public const val TEST_NAME_2: String = "fails_if_collection_type_is_not_serializable"
        public const val TEST_NAME_3: String = "fails_if_collection_type_is_primitive"
        public const val TEST_NAME_4: String = "fails_if_collection_type_is_array_like"
        public const val TEST_NAME_5: String = "concurrent_modification"
    }

    @Test
    public fun failsIfCollectionTypeIsNotSerializable(): TestResult =
        runDatabaseTest(TEST_NAME_1) { db ->
            assertFails {
                val collection = db.getObjectCollection<() -> Unit>("test")
                collection.insert { }
            }
        }

    @Test
    public fun failsIfCollectionTypeIsPrimitive(): TestResult =
        runDatabaseTest(TEST_NAME_2) { db ->
            val collection = db.getObjectCollection<Long>("test")
            assertFails { collection.insert(1L) }
        }

    @Test
    public fun failsIfCollectionTypeIsArrayLike(): TestResult =
        runDatabaseTest(TEST_NAME_3) { db ->
            val collection = db.getObjectCollection<List<TestUser>>("test")
            assertFails { collection.insert(listOf(Mario, Luigi)) }
        }

    @Test
    public fun concurrentModification(): TestResult =
        runDatabaseTest(TEST_NAME_4) { db ->
            val collection = db.getObjectCollection<TestUser>("test")
            collection.insert(Mario)

            val mutex = Mutex(true)

            launch {
                collection.updateWhere(
                    fieldSelector = TestUser::name.name,
                    fieldValue = Mario.name,
                ) {
                    mutex.lock()
                    it
                }
            }

            launch {
                delay(2.seconds)
                mutex.unlock()
            }

            collection.updateWhere(
                fieldSelector = TestUser::name.name,
                fieldValue = Mario.name,
            ) {
                it
            }
        }

    @Test
    public fun observesTypedChanges(): TestResult =
        runDatabaseTest("observes_typed_changes") { db ->
            val collection = db.getObjectCollection<TestUser>("test")
            val events = mutableListOf<CollectionChange<TestUser>>()
            val collectorJob =
                launch(start = CoroutineStart.UNDISPATCHED) {
                    collection.changes.take(5).toList(events)
                }

            val insertedMario = collection.insert(Mario)
            collection.updateWhere(
                fieldSelector = TestUser::name.name,
                fieldValue = Mario.name,
                upsert = false,
                update = insertedMario.copy(age = 99),
            )
            collection.updateWhere(
                fieldSelector = TestUser::name.name,
                fieldValue = Luigi.name,
                upsert = true,
                update = Luigi,
            )
            collection.removeWhere(TestUser::name.name, JsonPrimitive(Luigi.name))
            collection.clear()

            collectorJob.join()

            assertEquals(5, events.size)
            assertIs<CollectionChange.Inserted<TestUser>>(events[0])
            val updated = assertIs<CollectionChange.Updated<TestUser>>(events[1])
            assertEquals(Mario.age, updated.oldValue.age)
            assertEquals(99, updated.newValue.age)
            assertIs<CollectionChange.Inserted<TestUser>>(events[2])
            assertIs<CollectionChange.Removed<TestUser>>(events[3])
            assertIs<CollectionChange.Cleared>(events[4])
        }

    @JvmInline
    @Serializable
    private value class CustomId(
        val value: Uuid,
    )

    @Serializable
    private data class CustomIdEntity(
        @SerialName(KotlinDocumentStore.ID_PROPERTY_NAME) val id: CustomId,
        val label: String,
    )

    @Test
    public fun supportsValueClassUuidIdProvidedExternally(): TestResult =
        runDatabaseTest("supports_value_class_uuid_id_provided_externally") { db ->
            val collection = db.getObjectCollection<CustomIdEntity>("custom_id_test")
            val customId = CustomId(Uuid.random())
            val entity = CustomIdEntity(id = customId, label = "hello")

            val inserted = collection.insert(entity)
            assertEquals(entity, inserted)
            assertEquals(entity, collection.findById(customId.value))

            collection.updateById(customId.value) { it.copy(label = "world") }
            assertEquals("world", collection.findById(customId.value)?.label)

            val removed = collection.removeById(customId.value)
            assertEquals(customId, removed?.id)
            assertNull(collection.findById(customId.value))
        }
}
