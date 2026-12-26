package io.github.lamba92.kotlin.document.store.core

/**
 * Represents a mutation event emitted by a collection's `changes` flow.
 *
 * @param T The type of document stored in the collection.
 */
public sealed interface CollectionChange<out T> {
    /**
     * Emitted when a new document is inserted into the collection.
     */
    public data class Inserted<out T>(
        public val value: T,
    ) : CollectionChange<T>

    /**
     * Emitted when an existing document in the collection is updated.
     */
    public data class Updated<out T>(
        public val oldValue: T,
        public val newValue: T,
    ) : CollectionChange<T>

    /**
     * Emitted when a document is removed from the collection.
     */
    public data class Removed<out T>(
        public val value: T,
    ) : CollectionChange<T>

    /**
     * Emitted when all documents are removed via `clear()`.
     */
    public data object Cleared : CollectionChange<Nothing>
}

/**
 * Maps the document value of a [CollectionChange] using [transform], preserving [CollectionChange.Cleared].
 */
public inline fun <T, R> CollectionChange<T>.map(transform: (T) -> R): CollectionChange<R> =
    when (this) {
        is CollectionChange.Inserted -> CollectionChange.Inserted(value = transform(value))

        is CollectionChange.Updated ->
            CollectionChange.Updated(
                oldValue = transform(oldValue),
                newValue = transform(newValue),
            )

        is CollectionChange.Removed -> CollectionChange.Removed(value = transform(value))

        CollectionChange.Cleared -> CollectionChange.Cleared
    }
