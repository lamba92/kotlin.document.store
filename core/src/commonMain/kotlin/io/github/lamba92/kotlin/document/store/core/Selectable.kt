package io.github.lamba92.kotlin.document.store.core

import kotlin.reflect.KClass

/**
 * Marks a `@Serializable` class to generate a type-safe `<ClassName>Selectors` object and
 * `selectors` property, or marks a property to use an explicit selector type [with].
 */
@Target(AnnotationTarget.CLASS, AnnotationTarget.PROPERTY)
@Retention(AnnotationRetention.SOURCE)
public annotation class Selectable(
    public val with: KClass<*> = Unit::class,
)

/**
 * Marks an `object` to generate a type-safe selector hierarchy for an external `@Serializable`
 * class [forClass] in the object's package.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.SOURCE)
public annotation class Selector(
    public val forClass: KClass<*>,
)
