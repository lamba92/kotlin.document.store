package io.github.lamba92.kotlin.document.store.ksp

import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSAnnotation
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSFile
import com.google.devtools.ksp.symbol.KSPropertyDeclaration
import com.google.devtools.ksp.symbol.KSType
import com.google.devtools.ksp.symbol.Modifier
import com.google.devtools.ksp.validate
import com.squareup.kotlinpoet.AnnotationSpec
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.MemberName
import com.squareup.kotlinpoet.ParameterSpec
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.TypeSpec
import com.squareup.kotlinpoet.TypeVariableName
import com.squareup.kotlinpoet.ksp.toClassName
import com.squareup.kotlinpoet.ksp.writeTo

internal class SelectableSymbolProcessor(
    private val codeGenerator: CodeGenerator,
    private val logger: KSPLogger,
) : SymbolProcessor {
    private val generatedSelectorClasses = mutableSetOf<Pair<String, String>>()

    override fun process(resolver: Resolver): List<KSAnnotated> {
        val deferred = mutableListOf<KSAnnotated>()

        for (symbol in resolver.getSymbolsWithAnnotation(SELECTABLE_FQN)) {
            if (!symbol.validate()) {
                deferred += symbol
                continue
            }
            if (symbol is KSPropertyDeclaration) continue
            val cls = symbol as? KSClassDeclaration
            if (cls == null) {
                logger.error("@Selectable can only be applied to classes", symbol)
                continue
            }
            if (!cls.isSerializable()) {
                logger.error("@Selectable requires @Serializable on ${cls.qualifiedName?.asString()}", cls)
                continue
            }
            processTarget(
                targetClass = cls,
                outputPackage = cls.packageName.asString(),
                holderObject = null,
                originatingFile = cls.containingFile,
            )
        }

        for (symbol in resolver.getSymbolsWithAnnotation(SELECTOR_FQN)) {
            if (!symbol.validate()) {
                deferred += symbol
                continue
            }
            val holder = symbol as? KSClassDeclaration
            if (holder == null || holder.classKind != ClassKind.OBJECT) {
                logger.error("@Selector can only be applied to an object", symbol)
                continue
            }
            val annotation = holder.findAnnotation(SELECTOR_FQN) ?: continue
            val forClassType =
                annotation.arguments
                    .firstOrNull { it.name?.asString() == "forClass" }
                    ?.value as? KSType
            val targetCls = forClassType?.declaration as? KSClassDeclaration
            if (targetCls == null) {
                logger.error("@Selector(forClass = ...) must reference a class", holder)
                continue
            }
            if (!targetCls.isSerializable()) {
                logger.error("@Selector target ${targetCls.qualifiedName?.asString()} must be @Serializable", holder)
                continue
            }
            processTarget(
                targetClass = targetCls,
                outputPackage = holder.packageName.asString(),
                holderObject = holder,
                originatingFile = holder.containingFile,
            )
        }

        return deferred
    }

    private fun processTarget(
        targetClass: KSClassDeclaration,
        outputPackage: String,
        holderObject: KSClassDeclaration?,
        originatingFile: KSFile?,
    ) {
        val targetClassName = targetClass.toClassName()
        val selectorClassName = ClassName(outputPackage, "${targetClass.simpleName.asString()}Selector")

        val queue = ArrayDeque<KSClassDeclaration>()
        queue += targetClass

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val currentFqn = current.qualifiedName?.asString() ?: continue
            if (!generatedSelectorClasses.add(outputPackage to currentFqn)) continue
            emitSelectorClass(
                target = current,
                outputPackage = outputPackage,
                originatingFile = originatingFile,
                onNestedClass = { nested -> queue += nested },
            )
        }

        val entryFileName =
            if (holderObject != null) {
                "${holderObject.simpleName.asString()}Selectors"
            } else {
                "${targetClass.simpleName.asString()}Selectors"
            }
        val entryClassName = ClassName(outputPackage, entryFileName)

        val fileSpec =
            FileSpec
                .builder(outputPackage, entryFileName)
                .addAnnotation(optInInternalSelectorApi())
                .apply {
                    if (holderObject != null) {
                        val holderClassName = holderObject.toClassName()
                        if (holderObject.classKind == ClassKind.OBJECT) {
                            addProperty(
                                PropertySpec
                                    .builder("selectors", selectorClassName.parameterizedBy(targetClassName))
                                    .receiver(holderClassName)
                                    .getter(
                                        FunSpec
                                            .getterBuilder()
                                            .addStatement("return %T()", selectorClassName)
                                            .build(),
                                    ).build(),
                            )
                        } else {
                            addType(
                                TypeSpec
                                    .objectBuilder(entryClassName)
                                    .superclass(selectorClassName.parameterizedBy(targetClassName))
                                    .build(),
                            )
                        }
                    } else {
                        addType(
                            TypeSpec
                                .objectBuilder(entryClassName)
                                .superclass(selectorClassName.parameterizedBy(targetClassName))
                                .build(),
                        )
                        when {
                            targetClass.classKind == ClassKind.OBJECT ->
                                addProperty(
                                    PropertySpec
                                        .builder("selectors", entryClassName)
                                        .receiver(targetClassName)
                                        .getter(FunSpec.getterBuilder().addStatement("return %T", entryClassName).build())
                                        .build(),
                                )

                            targetClass.hasCustomSerializerOnly() ->
                                logger.warn(
                                    "${targetClassName.canonicalName} uses @Serializable(with = ...); " +
                                        "use $entryFileName directly instead of .selectors",
                                    targetClass,
                                )

                            else ->
                                addProperty(
                                    PropertySpec
                                        .builder("selectors", entryClassName)
                                        .receiver(targetClassName.nestedClass("Companion"))
                                        .getter(FunSpec.getterBuilder().addStatement("return %T", entryClassName).build())
                                        .build(),
                                )
                        }
                    }
                }.build()

        fileSpec.writeTo(codeGenerator, dependenciesFor(originatingFile))
    }

    private fun emitSelectorClass(
        target: KSClassDeclaration,
        outputPackage: String,
        originatingFile: KSFile?,
        onNestedClass: (KSClassDeclaration) -> Unit,
    ) {
        val selectorName = "${target.simpleName.asString()}Selector"
        val rootType = TypeVariableName("Root")

        val classBuilder =
            TypeSpec
                .classBuilder(selectorName)
                .addModifiers(KModifier.OPEN)
                .addTypeVariable(rootType)
                .primaryConstructor(
                    FunSpec
                        .constructorBuilder()
                        .addAnnotation(INTERNAL_SELECTOR_API)
                        .addParameter(
                            ParameterSpec
                                .builder("prefix", SELECTOR_PREFIX)
                                .defaultValue("%T", SELECTOR_PREFIX_ROOT)
                                .build(),
                        ).build(),
                ).addProperty(
                    PropertySpec
                        .builder("prefix", SELECTOR_PREFIX, KModifier.PRIVATE)
                        .initializer("prefix")
                        .build(),
                )

        for (prop in target.serializableProperties()) {
            val propName = prop.simpleName.asString()
            val serialName = prop.serialName()
            val propType = prop.type.resolve()
            val decl = propType.declaration as? KSClassDeclaration

            val propSpec =
                when {
                    prop.explicitSelectorClassName() != null -> {
                        val explicitSelector = prop.explicitSelectorClassName()!!.parameterizedBy(rootType)
                        PropertySpec
                            .builder(propName, explicitSelector)
                            .getter(
                                FunSpec
                                    .getterBuilder()
                                    .addStatement("return %T(prefix.%M(%S))", explicitSelector, CHILD_PREFIX_FN, serialName)
                                    .build(),
                            ).build()
                    }

                    propType.isCollectionType() -> {
                        val elemType =
                            propType.arguments
                                .firstOrNull()
                                ?.type
                                ?.resolve()
                        val elemDecl = elemType?.declaration as? KSClassDeclaration
                        if (elemDecl != null && elemDecl.isNestedObject()) {
                            onNestedClass(elemDecl)
                            val elemSelector =
                                ClassName(outputPackage, "${elemDecl.simpleName.asString()}Selector")
                                    .parameterizedBy(rootType)
                            PropertySpec
                                .builder(propName, QUERY_LIST_SELECTOR.parameterizedBy(rootType, elemSelector))
                                .getter(
                                    FunSpec
                                        .getterBuilder()
                                        .addStatement(
                                            "return %T(%T(prefix.%M(%S))) { %T(it) }",
                                            QUERY_LIST_SELECTOR,
                                            QUERY_SELECTOR,
                                            CHILD_FN,
                                            serialName,
                                            elemSelector,
                                        ).build(),
                                ).build()
                        } else {
                            PropertySpec
                                .builder(
                                    propName,
                                    QUERY_LIST_SELECTOR.parameterizedBy(rootType, QUERY_SELECTOR.parameterizedBy(rootType)),
                                ).getter(
                                    FunSpec
                                        .getterBuilder()
                                        .addStatement(
                                            "return %T(%T(prefix.%M(%S))) { %T(it.value) }",
                                            QUERY_LIST_SELECTOR,
                                            QUERY_SELECTOR,
                                            CHILD_FN,
                                            serialName,
                                            QUERY_SELECTOR,
                                        ).build(),
                                ).build()
                        }
                    }

                    decl != null && decl.isNestedObject() -> {
                        onNestedClass(decl)
                        val nestedSelector =
                            ClassName(outputPackage, "${decl.simpleName.asString()}Selector")
                                .parameterizedBy(rootType)
                        PropertySpec
                            .builder(propName, nestedSelector)
                            .getter(
                                FunSpec
                                    .getterBuilder()
                                    .addStatement("return %T(prefix.%M(%S))", nestedSelector, CHILD_PREFIX_FN, serialName)
                                    .build(),
                            ).build()
                    }

                    else -> {
                        PropertySpec
                            .builder(propName, QUERY_SELECTOR.parameterizedBy(rootType))
                            .getter(
                                FunSpec
                                    .getterBuilder()
                                    .addStatement("return %T(prefix.%M(%S))", QUERY_SELECTOR, CHILD_FN, serialName)
                                    .build(),
                            ).build()
                    }
                }
            classBuilder.addProperty(propSpec)
        }

        FileSpec
            .builder(outputPackage, selectorName)
            .addAnnotation(optInInternalSelectorApi())
            .addType(classBuilder.build())
            .build()
            .writeTo(codeGenerator, dependenciesFor(originatingFile))
    }

    private fun optInInternalSelectorApi(): AnnotationSpec =
        AnnotationSpec
            .builder(OPT_IN)
            .useSiteTarget(AnnotationSpec.UseSiteTarget.FILE)
            .addMember("%T::class", INTERNAL_SELECTOR_API)
            .build()

    private fun dependenciesFor(originatingFile: KSFile?): Dependencies =
        if (originatingFile != null) {
            Dependencies(aggregating = false, originatingFile)
        } else {
            Dependencies(aggregating = false)
        }

    private fun KSPropertyDeclaration.explicitSelectorClassName(): ClassName? {
        val ann = findAnnotation(SELECTABLE_FQN) ?: return null
        val withType =
            ann.arguments
                .firstOrNull { it.name?.asString() == "with" }
                ?.value as? KSType
                ?: return null
        val withDecl = withType.declaration as? KSClassDeclaration ?: return null
        if (withDecl.qualifiedName?.asString() == "kotlin.Unit") return null
        val selectorAnn = withDecl.findAnnotation(SELECTOR_FQN)
        return if (selectorAnn != null) {
            val targetType =
                selectorAnn.arguments
                    .firstOrNull { it.name?.asString() == "forClass" }
                    ?.value as? KSType
            val targetDecl = targetType?.declaration as? KSClassDeclaration ?: return null
            ClassName(withDecl.packageName.asString(), "${targetDecl.simpleName.asString()}Selector")
        } else {
            withDecl.toClassName()
        }
    }

    private fun KSClassDeclaration.serializableProperties(): List<KSPropertyDeclaration> {
        val constructorParamNames =
            primaryConstructor
                ?.parameters
                ?.mapNotNull { it.name?.asString() }
                ?.toSet()
                .orEmpty()
        return getAllProperties()
            .filter { prop ->
                !prop.hasAnnotation(TRANSIENT_FQN) &&
                    (prop.hasBackingField || prop.simpleName.asString() in constructorParamNames)
            }.toList()
    }

    private fun KSPropertyDeclaration.serialName(): String {
        val ann = findAnnotation(SERIAL_NAME_FQN)
        val arg = ann?.arguments?.firstOrNull()?.value as? String
        return arg ?: simpleName.asString()
    }

    private fun KSClassDeclaration.isSerializable(): Boolean = hasAnnotation(SERIALIZABLE_FQN)

    private fun KSClassDeclaration.hasCustomSerializerOnly(): Boolean {
        val ann = findAnnotation(SERIALIZABLE_FQN) ?: return false
        val withArg = ann.arguments.firstOrNull { it.name?.asString() == "with" }?.value as? KSType
        val withFqn = withArg?.declaration?.qualifiedName?.asString()
        val hasCustomWith = withFqn != null && withFqn != "kotlinx.serialization.KSerializer"
        val hasExplicitCompanion = declarations.any { it is KSClassDeclaration && it.isCompanionObject }
        return hasCustomWith && !hasExplicitCompanion
    }

    private fun KSClassDeclaration.isNestedObject(): Boolean {
        if (Modifier.VALUE in modifiers) return false
        if (classKind == ClassKind.ENUM_CLASS || classKind == ClassKind.ENUM_ENTRY) return false
        val fqn = qualifiedName?.asString() ?: return false
        if (fqn.startsWith("kotlin.") || fqn.startsWith("kotlinx.serialization.json.")) return false
        if (hasCustomSerializerOnly()) return false
        return isSerializable() && (classKind == ClassKind.CLASS || classKind == ClassKind.INTERFACE)
    }

    private fun KSType.isCollectionType(): Boolean {
        val fqn = declaration.qualifiedName?.asString() ?: return false
        return fqn in COLLECTION_FQNS
    }

    private fun KSAnnotated.hasAnnotation(fqn: String): Boolean = findAnnotation(fqn) != null

    private fun KSAnnotated.findAnnotation(fqn: String): KSAnnotation? =
        annotations.firstOrNull {
            it.annotationType
                .resolve()
                .declaration.qualifiedName
                ?.asString() == fqn
        }

    private companion object {
        const val CORE_PKG = "io.github.lamba92.kotlin.document.store.core"
        const val SELECTABLE_FQN = "$CORE_PKG.Selectable"
        const val SELECTOR_FQN = "$CORE_PKG.Selector"
        const val SERIALIZABLE_FQN = "kotlinx.serialization.Serializable"
        const val SERIAL_NAME_FQN = "kotlinx.serialization.SerialName"
        const val TRANSIENT_FQN = "kotlinx.serialization.Transient"

        val INTERNAL_SELECTOR_API = ClassName(CORE_PKG, "InternalSelectorApi")
        val SELECTOR_PREFIX = ClassName(CORE_PKG, "SelectorPrefix")
        val SELECTOR_PREFIX_ROOT = SELECTOR_PREFIX.nestedClass("Root")
        val QUERY_SELECTOR = ClassName(CORE_PKG, "QuerySelector")
        val QUERY_LIST_SELECTOR = ClassName(CORE_PKG, "QueryListSelector")
        val CHILD_FN = MemberName(CORE_PKG, "child")
        val CHILD_PREFIX_FN = MemberName(CORE_PKG, "childPrefix")
        val OPT_IN = ClassName("kotlin", "OptIn")

        val COLLECTION_FQNS =
            setOf(
                "kotlin.collections.List",
                "kotlin.collections.MutableList",
                "kotlin.collections.Set",
                "kotlin.collections.MutableSet",
                "kotlin.collections.Collection",
                "kotlin.collections.MutableCollection",
                "kotlin.Array",
            )
    }
}
