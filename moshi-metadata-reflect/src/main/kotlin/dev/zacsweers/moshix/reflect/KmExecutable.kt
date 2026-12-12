// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.reflect

import java.lang.reflect.Constructor
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import kotlin.metadata.KmClass
import kotlin.metadata.KmClassifier
import kotlin.metadata.isLocalClassName
import kotlin.metadata.isSecondary
import kotlin.metadata.isValue
import kotlin.metadata.jvm.KotlinClassMetadata
import kotlin.metadata.jvm.signature

/**
 * Simple facade over KM constructor-ish types, which could be a constructor or a static creator
 * method (inline value classes).
 */
internal sealed class KmExecutable<T : Any> {
  abstract val parameters: List<KtParameter>
  abstract val isDefault: Boolean
  abstract val needsDefaultMarker: Boolean

  companion object {
    /**
     * Checks if a type (from KM metadata) is an inline value class and returns its box-impl and
     * unbox-impl methods if so.
     *
     * Returns two nulls if this isn't an inline value class.
     *
     * [jvmType] is the type that the JVM signature uses for the value. It also returns two nulls if
     * [jvmType] is the value class itself. The JVM keeps some inline value class types boxed, such
     * as a nullable type whose underlying type is a primitive or is nullable. Those values need no
     * boxing. Pass `null` to skip this check.
     */
    internal fun findValueClassMethods(
      classifier: KmClassifier,
      classLoader: ClassLoader,
      jvmType: Class<*>?,
    ): Pair<Method?, Method?> {
      if (classifier !is KmClassifier.Class) {
        // Not a class type (could be type parameter, etc.)
        return null to null
      }

      // Local classes cannot be value classes, and their KM names do not map to binary names.
      if (classifier.name.isLocalClassName()) {
        return null to null
      }

      // Convert the KM class name to a JVM binary name. KM uses '/' as the package separator and
      // '.' as the nested class separator, so `pkg/Outer.Inner` becomes `pkg.Outer$Inner`.
      val className = classifier.name.replace('.', '$').replace('/', '.')
      val clazz =
        try {
          classLoader.loadClass(className)
        } catch (_: ClassNotFoundException) {
          return null to null
        }

      // The JVM already stores the boxed value class
      if (jvmType == clazz) {
        return null to null
      }

      // Check if it's an inline value class using Kotlin metadata
      val metadata = clazz.getAnnotation(Metadata::class.java) ?: return null to null
      val classMetadata = KotlinClassMetadata.readLenient(metadata)
      if (classMetadata !is KotlinClassMetadata.Class) {
        return null to null
      }
      val kmClass = classMetadata.kmClass
      if (!kmClass.isInlineValueClass) {
        return null to null
      }

      // Find the box-impl and unbox-impl methods
      val boxImplMethod =
        clazz.declaredMethods.firstOrNull { it.name == "box-impl" } ?: return null to null

      val unboxImplMethod =
        clazz.declaredMethods.firstOrNull { it.name == "unbox-impl" } ?: return null to null

      boxImplMethod.isAccessible = true
      unboxImplMethod.isAccessible = true
      return boxImplMethod to unboxImplMethod
    }

    operator fun invoke(rawType: Class<*>, kmClass: KmClass): KmExecutable<*>? {
      // If this is an inline value class, the "constructor" will actually be a static creator
      // function
      val isInline = kmClass.isInlineValueClass
      val constructorsBySignature: Map<String, Invokable> =
        if (isInline) {
          // kmConstructorSignature is something like constructor-impl(I)I
          // Need to look up the matching static function
          rawType.declaredMethods
            .filter { Modifier.isStatic(it.modifiers) }
            .associateBy({ it.jvmMethodSignature }, { Invokable.InvokableMethod(it) })
        } else {
          rawType.declaredConstructors.associateBy(
            { it.jvmMethodSignature },
            { Invokable.InvokableConstructor(it) },
          )
        }
      val kmConstructor = kmClass.constructors.find { !it.isSecondary } ?: return null
      val kmConstructorSignature = kmConstructor.signature?.toString() ?: return null
      val jvmConstructor = constructorsBySignature[kmConstructorSignature] ?: return null

      val parameters =
        kmConstructor.valueParameters.withIndex().map { (index, kmParam) ->
          // Check if this parameter's type is a value class that the JVM signature unboxes
          val parameterType = jvmConstructor.parameterTypes[index]
          val (parameterValueClassBoxer, parameterValueClassUnboxer) =
            findValueClassMethods(kmParam.type.classifier, rawType.classLoader, parameterType)
          KtParameter(
            kmParam,
            index,
            parameterType,
            jvmConstructor.parameterAnnotations[index].toList(),
            parameterValueClassBoxer,
            parameterValueClassUnboxer,
          )
        }
      val anyOptional = parameters.any { it.declaresDefaultValue }
      val actualConstructor =
        if (anyOptional) {
          constructorsBySignature[jvmConstructor.defaultsSignature()] ?: return null
        } else {
          jvmConstructor
        }

      actualConstructor.setAccessible()

      return if (isInline) {
        // Things get quirky here. KM will return the primary constructor for the value class
        // as a constructor-impl static function, BUT this function always only returns the
        // underlying type. What we want is the boxed type, so we need to be able to invoke the
        // constructor and then be able to pass it on to the box-impl function to get the full
        // instance. We can't just skip ahead and use only the box-impl function because the
        // constructor is the only one that handles default values

        val boxImpl =
          constructorsBySignature.entries.first { it.key.startsWith("box-impl") }.value
            as Invokable.InvokableMethod
        KmExecutableFunction(
          (actualConstructor as Invokable.InvokableMethod).method,
          parameters,
          anyOptional,
          boxImpl.method,
        )
      } else {
        KmExecutableConstructor(
          (actualConstructor as Invokable.InvokableConstructor).constructor,
          parameters,
          anyOptional,
        )
      }
    }
  }

  private fun prepareFinalArgs(arguments: Array<Any?>, masks: List<Int>): Array<Any?> {
    if (!needsDefaultMarker) return arguments

    val allArgs = ArrayList<Any?>(arguments.size + masks.size + 1)
    allArgs.addAll(arguments)
    if (isDefault) {
      allArgs.addAll(masks)
    }
    allArgs.add(null) // DefaultConstructorMarker
    return allArgs.toTypedArray()
  }

  @Suppress("UNCHECKED_CAST")
  fun <T> newInstance(arguments: Array<Any?>, masks: List<Int>): T {
    return when (this) {
      is KmExecutableConstructor -> {
        val finalArgs = prepareFinalArgs(arguments, masks)
        defaultsExecutable.newInstance(*finalArgs)
      }

      is KmExecutableFunction -> {
        val finalArgs = prepareFinalArgs(arguments, masks)
        // First get the instance returned by the constructor-impl
        val instance = defaultsExecutable.invoke(null, *finalArgs)
        // Then box it
        boxImpl.invoke(null, instance)
      }
    }
      as T
  }

  class KmExecutableConstructor(
    val defaultsExecutable: Constructor<*>,
    override val parameters: List<KtParameter>,
    override val isDefault: Boolean,
  ) : KmExecutable<Constructor<*>>() {
    override val needsDefaultMarker = defaultsExecutable.parameterTypes.endsWithMarker()
  }

  class KmExecutableFunction(
    val defaultsExecutable: Method,
    override val parameters: List<KtParameter>,
    override val isDefault: Boolean,
    val boxImpl: Method,
  ) : KmExecutable<Method>() {
    override val needsDefaultMarker = defaultsExecutable.parameterTypes.endsWithMarker()
  }
}

/**
 * Returns true if these parameter types end with a `DefaultConstructorMarker`. Defaults executables
 * have one, and so do executables that Kotlin mangles because they take inline value class
 * parameters. The callers pass `null` for it.
 */
private fun Array<Class<*>>.endsWithMarker(): Boolean =
  lastOrNull()?.name == "kotlin.jvm.internal.DefaultConstructorMarker"

/**
 * Returns true if this is an inline value class, declared with `inline` (Kotlin 2.5.20+) or
 * `@JvmInline`. Kotlin metadata only records an underlying property for inline value classes.
 *
 * Full value classes, including ones with a single property, report `isValue` but compile to
 * regular JVM classes with a real constructor and no box-impl/unbox-impl functions.
 */
internal val KmClass.isInlineValueClass: Boolean
  get() = isValue && inlineClassUnderlyingPropertyName != null
