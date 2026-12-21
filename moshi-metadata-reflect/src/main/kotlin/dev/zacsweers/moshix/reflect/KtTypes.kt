// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.reflect

import com.squareup.moshi.Types
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Type
import kotlin.metadata.KmClass
import kotlin.metadata.KmClassifier
import kotlin.metadata.KmClassifier.TypeAlias
import kotlin.metadata.KmClassifier.TypeParameter
import kotlin.metadata.KmProperty
import kotlin.metadata.KmType
import kotlin.metadata.KmValueParameter
import kotlin.metadata.declaresDefaultValue
import kotlin.metadata.isLocalClassName
import kotlin.metadata.isNullable

private fun defaultPrimitiveValue(type: Type): Any? =
  if (type is Class<*> && type.isPrimitive) {
    when (type) {
      Boolean::class.java -> false
      Char::class.java -> 0.toChar()
      Byte::class.java -> 0.toByte()
      Short::class.java -> 0.toShort()
      Int::class.java -> 0
      Float::class.java -> 0f
      Long::class.java -> 0L
      Double::class.java -> 0.0
      Void.TYPE -> throw IllegalStateException("Parameter with void type is illegal")
      else -> throw UnsupportedOperationException("Unknown primitive: $type")
    }
  } else {
    null
  }

internal val KmType.canonicalName: String
  get() {
    return buildString {
      val classifierString =
        when (val cl = classifier) {
          is KmClassifier.Class -> createClassName(cl.name)
          is TypeAlias -> createClassName(cl.name)
          is TypeParameter -> arguments[cl.id].type?.canonicalName ?: "*"
        }
      append(classifierString)

      val args =
        arguments.joinToString(", ") {
          "${it.variance?.name.orEmpty()} ${it.type?.canonicalName ?: "*"}".trim()
        }

      if (args.isNotBlank()) {
        append('<')
        append(args)
        append('>')
      }
    }
  }

/**
 * Creates a canonical class name as represented in Metadata's [kotlin.metadata.ClassName], where
 * package names in this name are separated by '/' and class names are separated by '.'.
 *
 * Example ClassName that we want to canonicalize: `"java/util/Map.Entry"`.
 *
 * Local classes are prefixed with ".", but for Moshi's use case we don't deal with those.
 */
private fun createClassName(kotlinMetadataName: String): String {
  require(!kotlinMetadataName.isLocalClassName()) {
    "Local/anonymous classes are not supported: $kotlinMetadataName"
  }
  return kotlinMetadataName.replace("/", ".")
}

internal data class KtParameter(
  val km: KmValueParameter,
  val index: Int,
  val rawType: Class<*>,
  val annotations: List<Annotation>,
  val valueClassBoxer: Method? = null,
  val valueClassUnboxer: Method? = null,
) {
  val name
    get() = km.name

  val declaresDefaultValue
    get() = km.declaresDefaultValue

  val isNullable
    get() = km.type.isNullable
}

internal data class KtConstructor(val type: Class<*>, val kmExecutable: KmExecutable<*>) {
  val isDefault: Boolean
    get() = kmExecutable.isDefault

  val parameters: List<KtParameter>
    get() = kmExecutable.parameters

  fun <R> callBy(argumentsMap: IndexedParameterMap): R {
    val arguments = ArrayList<Any?>(parameters.size)
    var mask = 0
    val masks = ArrayList<Int>(1)
    var index = 0

    for (parameter in parameters) {
      if (index != 0 && index % Integer.SIZE == 0) {
        masks += mask
        mask = 0
        index = 0
      }

      val possibleArg = argumentsMap[parameter]
      val usePossibleArg = possibleArg != null || parameter in argumentsMap
      when {
        usePossibleArg -> {
          // If this parameter is a value class, we need to unbox it
          val unboxer = parameter.valueClassUnboxer
          val actualArg =
            if (unboxer != null && possibleArg != null) {
              // The possibleArg is the boxed value class instance
              // Call unbox-impl on the instance to get the underlying primitive value
              unboxer.invoke(possibleArg)
            } else {
              possibleArg
            }
          arguments += actualArg
        }

        parameter.declaresDefaultValue -> {
          arguments += defaultPrimitiveValue(parameter.rawType)
          mask = mask or (1 shl (index % Integer.SIZE))
        }

        else -> {
          throw IllegalArgumentException(
            "No argument provided for a required parameter: $parameter"
          )
        }
      }

      index++
    }

    // Add the final mask if we have default parameters
    if (isDefault) {
      masks += mask
    }

    @Suppress("UNCHECKED_CAST")
    return kmExecutable.newInstance(arguments.toTypedArray(), masks) as R
  }

  companion object {
    fun primary(rawType: Class<*>, kmClass: KmClass): KtConstructor? {
      val kmExecutable = KmExecutable(rawType, kmClass) ?: return null
      return KtConstructor(rawType, kmExecutable)
    }
  }
}

internal data class KtProperty(
  val km: KmProperty,
  val jvmField: Field?,
  val jvmGetter: Method?,
  val jvmSetter: Method?,
  val jvmAnnotationsMethod: Method?,
  val parameter: KtParameter?,
  val valueClassBoxer: Method? = null,
  val valueClassUnboxer: Method? = null,
  /**
   * The declared type of a generic inline value class property, with its type arguments. It is read
   * from Kotlin metadata, and is null if this is not such a property or the type has no known Java
   * type.
   */
  val valueClassType: Type? = null,
) {
  init {
    jvmField?.isAccessible = true
    jvmGetter?.isAccessible = true
    jvmSetter?.isAccessible = true
  }

  val name
    get() = km.name

  private val rawJavaType =
    jvmField?.genericType
      ?: jvmGetter?.genericReturnType
      ?: jvmSetter?.genericParameterTypes[0]
      ?: error(
        "No type information available for property '${km.name}' with type '${km.returnType.canonicalName}'."
      )

  /**
   * The Java type for this property. For inline value classes, this returns the value class type,
   * not the underlying type.
   *
   * If the JVM stores the boxed value class, this is the type in the JVM signature. If the JVM
   * stores the underlying value, the signature has no type arguments for a generic inline value
   * class. This is then [valueClassType], or the raw value class if that is null.
   */
  val javaType: Type
    get() {
      val valueClass = valueClass ?: return rawJavaType
      return if (Types.getRawType(rawJavaType) == valueClass) {
        rawJavaType
      } else {
        valueClassType ?: valueClass
      }
    }

  private val valueClass: Class<*>? = valueClassBoxer?.declaringClass

  /**
   * The `box-impl` function to call on values read from the getter (or the field, if there is no
   * getter), or null if they need no boxing.
   *
   * The JVM keeps some inline value class types boxed. For example, a `Label?` that wraps a
   * `String?` is a boxed `Label` on the JVM. Unboxing it would turn `Label(null)` into `null`.
   */
  val readBoxer: Method? = valueClassBoxer?.takeIf {
    (jvmGetter?.returnType ?: jvmField?.type) != valueClass
  }

  /**
   * The `unbox-impl` function to call on values passed to the setter (or the field, if there is no
   * setter), or null if they need no unboxing. See [readBoxer].
   */
  val writeUnboxer: Method? = valueClassUnboxer?.takeIf {
    (jvmSetter?.parameterTypes?.get(0) ?: jvmField?.type) != valueClass
  }

  val annotations: Set<Annotation> by lazy {
    val set = LinkedHashSet<Annotation>()
    jvmField?.annotations?.let { set += it }
    jvmGetter?.annotations?.let { set += it }
    jvmSetter?.annotations?.let { set += it }
    jvmAnnotationsMethod?.annotations?.let { set += it }
    parameter?.annotations?.let { set += it }
    set
  }
}
