// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.reflect

import com.squareup.moshi.Types
import java.lang.reflect.Type
import java.lang.reflect.TypeVariable
import kotlin.metadata.KmClass
import kotlin.metadata.KmClassifier
import kotlin.metadata.KmType
import kotlin.metadata.KmVariance
import kotlin.metadata.isLocalClassName

/**
 * Kotlin classes that have no class file of their own, and the Java classes that the JVM uses for
 * them in a type argument. Primitives are boxed there. This matches `JavaToKotlinClassMap` in the
 * Kotlin compiler.
 */
private val KOTLIN_TO_JAVA_CLASSES: Map<String, Class<*>> =
  mapOf(
    "kotlin/Any" to Any::class.java,
    "kotlin/String" to String::class.java,
    "kotlin/CharSequence" to CharSequence::class.java,
    "kotlin/Throwable" to Throwable::class.java,
    "kotlin/Cloneable" to Cloneable::class.java,
    "kotlin/Number" to Number::class.java,
    "kotlin/Comparable" to Comparable::class.java,
    "kotlin/Enum" to Enum::class.java,
    "kotlin/Annotation" to Annotation::class.java,
    "kotlin/Nothing" to Void::class.java,
    "kotlin/Boolean" to Boolean::class.javaObjectType,
    "kotlin/Char" to Char::class.javaObjectType,
    "kotlin/Byte" to Byte::class.javaObjectType,
    "kotlin/Short" to Short::class.javaObjectType,
    "kotlin/Int" to Int::class.javaObjectType,
    "kotlin/Float" to Float::class.javaObjectType,
    "kotlin/Long" to Long::class.javaObjectType,
    "kotlin/Double" to Double::class.javaObjectType,
    "kotlin/BooleanArray" to BooleanArray::class.java,
    "kotlin/CharArray" to CharArray::class.java,
    "kotlin/ByteArray" to ByteArray::class.java,
    "kotlin/ShortArray" to ShortArray::class.java,
    "kotlin/IntArray" to IntArray::class.java,
    "kotlin/FloatArray" to FloatArray::class.java,
    "kotlin/LongArray" to LongArray::class.java,
    "kotlin/DoubleArray" to DoubleArray::class.java,
    "kotlin/collections/Iterable" to Iterable::class.java,
    "kotlin/collections/MutableIterable" to Iterable::class.java,
    "kotlin/collections/Iterator" to Iterator::class.java,
    "kotlin/collections/MutableIterator" to Iterator::class.java,
    "kotlin/collections/Collection" to Collection::class.java,
    "kotlin/collections/MutableCollection" to Collection::class.java,
    "kotlin/collections/List" to List::class.java,
    "kotlin/collections/MutableList" to List::class.java,
    "kotlin/collections/Set" to Set::class.java,
    "kotlin/collections/MutableSet" to Set::class.java,
    "kotlin/collections/ListIterator" to ListIterator::class.java,
    "kotlin/collections/MutableListIterator" to ListIterator::class.java,
    "kotlin/collections/Map" to Map::class.java,
    "kotlin/collections/MutableMap" to Map::class.java,
    "kotlin/collections/Map.Entry" to Map.Entry::class.java,
    "kotlin/collections/MutableMap.MutableEntry" to Map.Entry::class.java,
  )

/**
 * Returns the Java type variable of [declaringClass] for the Kotlin type parameter with [id], or
 * null if there is none. [kmClass] is the Kotlin metadata of [declaringClass].
 */
internal fun typeVariableOf(declaringClass: Class<*>, kmClass: KmClass, id: Int): TypeVariable<*>? {
  val name = kmClass.typeParameters.firstOrNull { it.id == id }?.name ?: return null
  return declaringClass.typeParameters.firstOrNull { it.name == name }
}

/**
 * Returns the Java type for this Kotlin type as a type argument or a class type, or null if it has
 * no known Java type. Callers must have a fallback for null.
 *
 * Kotlin metadata is the only source of the type arguments of a generic inline value class that the
 * JVM stores unboxed. For example, the JVM stores a `Box<Int>` property as an `Object` with no
 * generic signature.
 *
 * Primitives map to their boxed classes, because this never returns the type of an unboxed value.
 * [typeVariable] returns the Java type variable for a Kotlin type parameter id.
 */
internal fun KmType.toJavaType(classLoader: ClassLoader, typeVariable: (Int) -> Type?): Type? {
  val rawClass =
    when (val classifier = classifier) {
      is KmClassifier.TypeParameter -> return typeVariable(classifier.id)
      is KmClassifier.TypeAlias -> return null
      is KmClassifier.Class -> {
        if (classifier.name == "kotlin/Array") {
          val component = arguments.singleOrNull()?.type ?: return null
          val componentType = component.toJavaType(classLoader, typeVariable) ?: return null
          return if (componentType is Class<*>) {
            java.lang.reflect.Array.newInstance(componentType, 0).javaClass
          } else {
            Types.arrayOf(componentType)
          }
        }
        KOTLIN_TO_JAVA_CLASSES[classifier.name]
          ?: loadClass(classifier.name, classLoader)
          ?: return null
      }
    }

  // An inner class also lists the type arguments of its outer classes. Those are not supported.
  if (arguments.size != rawClass.typeParameters.size) {
    return null
  }
  if (arguments.isEmpty()) {
    return rawClass
  }

  val typeArguments = arguments.map { projection ->
    // A star projection has no type
    val argument = projection.type ?: return@map Types.subtypeOf(Any::class.java)
    val argumentType = argument.toJavaType(classLoader, typeVariable) ?: return null
    when (projection.variance) {
      KmVariance.OUT -> Types.subtypeOf(argumentType)
      KmVariance.IN -> Types.supertypeOf(argumentType)
      else -> argumentType
    }
  }
  // Moshi requires the owner of a nested class
  return Types.newParameterizedTypeWithOwner(
    rawClass.enclosingClass,
    rawClass,
    *typeArguments.toTypedArray(),
  )
}

/**
 * Loads the class with the Kotlin metadata [name]. Kotlin metadata uses '/' as the package
 * separator and '.' as the nested class separator, so `pkg/Outer.Inner` is `pkg.Outer$Inner`.
 */
private fun loadClass(name: String, classLoader: ClassLoader): Class<*>? {
  // The names of local classes do not map to binary names
  if (name.isLocalClassName()) {
    return null
  }
  return try {
    classLoader.loadClass(name.replace('.', '$').replace('/', '.'))
  } catch (_: ClassNotFoundException) {
    null
  }
}
