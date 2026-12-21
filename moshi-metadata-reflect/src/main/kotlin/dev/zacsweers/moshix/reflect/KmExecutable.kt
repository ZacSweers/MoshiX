// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.reflect

import com.squareup.moshi.internal.Util
import java.lang.reflect.Constructor
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import kotlin.metadata.KmClass
import kotlin.metadata.KmClassifier
import kotlin.metadata.KmType
import kotlin.metadata.KmValueParameter
import kotlin.metadata.declaresDefaultValue
import kotlin.metadata.isDefinitelyNonNull
import kotlin.metadata.isLocalClassName
import kotlin.metadata.isNullable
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
      val inlineClass = loadInlineValueClass(classifier, classLoader) ?: return null to null
      return findValueClassMethods(inlineClass.jvmClass, jvmType)
    }

    /** Like the overload above, for an inline value class that is already loaded. */
    private fun findValueClassMethods(
      clazz: Class<*>,
      jvmType: Class<*>?,
    ): Pair<Method?, Method?> {
      // The JVM already stores the boxed value class
      if (jvmType == clazz) {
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

      val classLoader = rawType.classLoader
      // The inline value class of each parameter's type, or null if its type is not one.
      val inlineClasses =
        kmConstructor.valueParameters.map { loadInlineValueClass(it.type.classifier, classLoader) }

      val anyOptional = kmConstructor.valueParameters.any { it.declaresDefaultValue }
      val actualConstructor =
        if (anyOptional) {
          val boxedParameterTypes =
            kmConstructor.valueParameters.mapIndexed { index, kmParam ->
              boxedDefaultsParameterType(
                kmParam,
                inlineClasses[index],
                jvmConstructor.parameterTypes[index],
                classLoader,
              )
            }
          constructorsBySignature[jvmConstructor.defaultsSignature(boxedParameterTypes)]
            ?: return null
        } else {
          jvmConstructor
        }

      val parameters =
        kmConstructor.valueParameters.withIndex().map { (index, kmParam) ->
          // Check if this parameter's type is a value class that the JVM signature unboxes. This
          // uses the executable that is called, because the defaults executable keeps some
          // parameters boxed that the primary one unboxes.
          val parameterType = actualConstructor.parameterTypes[index]
          val (parameterValueClassBoxer, parameterValueClassUnboxer) =
            inlineClasses[index]?.let { findValueClassMethods(it.jvmClass, parameterType) }
              ?: (null to null)
          KtParameter(
            kmParam,
            index,
            parameterType,
            jvmConstructor.parameterAnnotations[index].toList(),
            parameterValueClassBoxer,
            parameterValueClassUnboxer,
          )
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
        // `box-impl` is public, but the class is not if it is a private top-level class.
        boxImpl.setAccessible()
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

/** An inline value class and its Kotlin metadata. */
private class InlineValueClass(val jvmClass: Class<*>, val km: KmClass)

/**
 * Loads the class that [classifier] names and its Kotlin metadata. Returns null if it is not an
 * inline value class.
 */
private fun loadInlineValueClass(
  classifier: KmClassifier,
  classLoader: ClassLoader,
): InlineValueClass? {
  if (classifier !is KmClassifier.Class) {
    // Not a class type (could be type parameter, etc.)
    return null
  }

  // Local classes cannot be value classes, and their KM names do not map to binary names.
  if (classifier.name.isLocalClassName()) {
    return null
  }

  // Convert the KM class name to a JVM binary name. KM uses '/' as the package separator and
  // '.' as the nested class separator, so `pkg/Outer.Inner` becomes `pkg.Outer$Inner`.
  val className = classifier.name.replace('.', '$').replace('/', '.')
  val clazz =
    try {
      classLoader.loadClass(className)
    } catch (_: ClassNotFoundException) {
      return null
    }

  // Check if it's an inline value class using Kotlin metadata
  val metadata = clazz.getAnnotation(Metadata::class.java) ?: return null
  val classMetadata = KotlinClassMetadata.readLenient(metadata)
  if (classMetadata !is KotlinClassMetadata.Class) {
    return null
  }
  val kmClass = classMetadata.kmClass
  if (!kmClass.isInlineValueClass) {
    return null
  }
  return InlineValueClass(clazz, kmClass)
}

/**
 * Returns the inline value class that the defaults executable takes for [parameter], or null if it
 * takes the same type as the primary executable, which is [primaryType]. [inlineClass] is the
 * inline value class of the parameter's type, if it is one.
 *
 * The Kotlin compiler makes a parameter with a default value nullable in the defaults executable,
 * unless the JVM passes it as a primitive. A nullable inline value class type stays boxed if its
 * underlying type is nullable. So a `Label` that wraps a `String?` is a `String` in the primary
 * constructor and a boxed `Label` in the defaults constructor. This matches
 * `JvmDefaultArgumentFunctionFactory` and `InlineClassAbi.unboxType` in the Kotlin compiler.
 */
private fun boxedDefaultsParameterType(
  parameter: KmValueParameter,
  inlineClass: InlineValueClass?,
  primaryType: Class<*>,
  classLoader: ClassLoader,
): Class<*>? {
  if (
    inlineClass == null ||
      !parameter.declaresDefaultValue ||
      parameter.type.isNullable ||
      primaryType.isPrimitive
  ) {
    return null
  }
  return inlineClass.jvmClass.takeIf { inlineClass.km.unboxedUnderlyingTypeIsNullable(classLoader) }
}

/**
 * Returns true if the type that this inline value class unboxes to is nullable. The JVM unboxes
 * nested inline value classes in one step, so this looks through non-null ones.
 */
private fun KmClass.unboxedUnderlyingTypeIsNullable(classLoader: ClassLoader): Boolean {
  val underlying = inlineClassUnderlyingType ?: return false
  if (underlying.isNullable) {
    return true
  }
  return when (val classifier = underlying.classifier) {
    is KmClassifier.Class -> {
      val nested = loadInlineValueClass(classifier, classLoader) ?: return false
      nested.km.unboxedUnderlyingTypeIsNullable(classLoader)
    }
    is KmClassifier.TypeParameter -> {
      !underlying.isDefinitelyNonNull && hasNullableUpperBound(classifier.id)
    }
    is KmClassifier.TypeAlias -> false
  }
}

/**
 * Returns true if the type parameter with [id] can hold `null`. A type parameter with no declared
 * upper bound has the bound `Any?`.
 */
private fun KmClass.hasNullableUpperBound(id: Int): Boolean {
  val typeParameter = typeParameters.firstOrNull { it.id == id } ?: return true
  if (typeParameter.upperBounds.isEmpty()) {
    return true
  }
  return typeParameter.upperBounds.any { bound ->
    val classifier = bound.classifier
    bound.isNullable ||
      (classifier is KmClassifier.TypeParameter &&
        !bound.isDefinitelyNonNull &&
        hasNullableUpperBound(classifier.id))
  }
}

/**
 * Returns a function that creates an instance of the inline value class type [type] whose
 * underlying value is `null`, like `Label(null)`. Returns null if [type] is nullable, is not an
 * inline value class, is a platform type, or has an underlying type that cannot hold `null`.
 *
 * An inline value class with a `null` underlying value is written as a JSON `null` when it is
 * written as a bare value. Adapters from `Moshi` are null-safe and read that back as a `null`
 * reference, so the adapter of the enclosing class replaces it with this instance for a non-null
 * property. This matches kotlinx.serialization. `JsonWriter` leaves null values out by default, so
 * the adapter also uses this instance for a required property that has no value in the JSON.
 *
 * The function calls the primary constructor, so it runs the class's `init` blocks.
 */
internal fun nullUnderlyingInstanceFactory(type: KmType, classLoader: ClassLoader): (() -> Any)? {
  if (type.isNullable) {
    return null
  }
  val inlineClass = loadInlineValueClass(type.classifier, classLoader) ?: return null
  // The factory never creates the adapter of a platform type like `kotlin.Result`, so its JSON
  // form is not the bare form, and a JSON `null` does not stand for an instance of it.
  if (Util.isPlatformType(inlineClass.jvmClass)) {
    return null
  }
  val underlying = inlineClass.km.inlineClassUnderlyingType ?: return null
  // Creates the underlying value if it is another inline value class, like the `Label(null)` in
  // `Outer(Label(null))`. Null means that the underlying value is `null` itself.
  val classifier = underlying.classifier
  val nested: (() -> Any)? =
    if (underlying.isNullable) {
      null
    } else if (classifier is KmClassifier.TypeParameter) {
      if (underlying.isDefinitelyNonNull) {
        // `T & Any` can't hold `null`, even if the type argument is nullable.
        return null
      }
      // The type argument of this use of the class replaces the type parameter. A star projection
      // has no type.
      val index = inlineClass.km.typeParameters.indexOfFirst { it.id == classifier.id }
      val typeArgument = type.arguments.getOrNull(index)?.type ?: return null
      if (typeArgument.isNullable) {
        null
      } else {
        // The type argument can be an inline value class, like the `Label` in `Box<Label>`.
        nullUnderlyingInstanceFactory(typeArgument, classLoader) ?: return null
      }
    } else {
      nullUnderlyingInstanceFactory(underlying, inlineClass.jvmClass.classLoader) ?: return null
    }
  val constructor = KtConstructor.primary(inlineClass.jvmClass, inlineClass.km) ?: return null
  return {
    constructor.callBy(IndexedParameterMap(constructor.parameters, arrayOf(nested?.invoke())))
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
