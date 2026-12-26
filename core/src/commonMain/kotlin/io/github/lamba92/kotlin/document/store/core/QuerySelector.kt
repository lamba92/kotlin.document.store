package io.github.lamba92.kotlin.document.store.core

import kotlin.jvm.JvmInline

/**
 * Marks selector APIs that are intended for `kotlin-document-store` internals and generated
 * selector code only.
 */
@RequiresOptIn(
    level = RequiresOptIn.Level.ERROR,
    message = "Internal KDS selector API intended for generated code only.",
)
@Retention(AnnotationRetention.BINARY)
public annotation class InternalSelectorApi

/**
 * Represents the current path prefix in a generated selector hierarchy.
 */
@InternalSelectorApi
public sealed interface SelectorPrefix {
    /**
     * Top-level prefix with no parent path segments.
     */
    @InternalSelectorApi
    public data object Root : SelectorPrefix

    /**
     * Nested prefix holding the accumulated dot-separated [value].
     */
    @InternalSelectorApi
    @JvmInline
    public value class Nested(
        public val value: String,
    ) : SelectorPrefix
}

/**
 * Returns the full dot-separated path for a child field [name].
 */
@InternalSelectorApi
public fun SelectorPrefix.child(name: String): String =
    when (this) {
        SelectorPrefix.Root -> name
        is SelectorPrefix.Nested -> "$value.$name"
    }

/**
 * Returns a [SelectorPrefix] targeting a nested child field [name].
 */
@InternalSelectorApi
public fun SelectorPrefix.childPrefix(name: String): SelectorPrefix = SelectorPrefix.Nested(child(name))

/**
 * Type-safe wrapper around a dot-separated JSON selector path (e.g. `"address.city"` or `"items.$0.name"`).
 *
 * @param T Phantom root document type used at compile time to ensure selectors match their [ObjectCollection].
 */
@JvmInline
public value class QuerySelector<T>
    @InternalSelectorApi
    constructor(
        @property:InternalSelectorApi
        public val path: String,
    )

/**
 * Typed selector for a list/collection field at [selector], supporting element indexing via `[index]`.
 */
public class QueryListSelector<Root, out E>
    @InternalSelectorApi
    constructor(
        public val selector: QuerySelector<Root>,
        private val elementFactory: (SelectorPrefix.Nested) -> E,
    ) {
        /**
         * Returns a selector targeting the element at [index] (`"${selector.path}.$$index"`).
         */
        public operator fun get(index: Int): E = elementFactory(SelectorPrefix.Nested("${selector.path}.$$index"))
    }
