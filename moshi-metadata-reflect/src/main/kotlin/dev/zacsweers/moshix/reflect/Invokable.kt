// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.reflect

import com.squareup.moshi.internal.Util.DEFAULT_CONSTRUCTOR_MARKER
import java.lang.reflect.Constructor
import java.lang.reflect.Method

private val DEFAULT_CONSTRUCTOR_SIGNATURE by
  lazy(LazyThreadSafetyMode.NONE) { DEFAULT_CONSTRUCTOR_MARKER!!.descriptor }

/**
 * A thin wrapper over [Constructor] and [Method] to avoid using [java.lang.reflect.Executable],
 * which is not available on Android until API 26.
 */
internal sealed interface Invokable {
  val parameterTypes: Array<Class<*>>
  val parameterAnnotations: Array<Array<Annotation>>
  val jvmMethodSignature: String

  fun setAccessible()

  /**
   * Returns the JVM signature of the synthetic defaults executable of this executable.
   *
   * [boxedParameterTypes] has one entry for each parameter. A non-null entry is the type that the
   * defaults executable uses for that parameter in place of this executable's type.
   */
  fun defaultsSignature(boxedParameterTypes: List<Class<*>?>): String

  @JvmInline
  value class InvokableConstructor(val constructor: Constructor<*>) : Invokable {
    override val parameterTypes: Array<Class<*>>
      get() = constructor.parameterTypes

    override val parameterAnnotations: Array<Array<Annotation>>
      get() = constructor.parameterAnnotations

    override val jvmMethodSignature: String
      get() = constructor.jvmMethodSignature

    override fun setAccessible() {
      constructor.isAccessible = true
    }

    override fun defaultsSignature(boxedParameterTypes: List<Class<*>?>): String {
      return buildDefaultsSignature("<init>", parameterTypes, boxedParameterTypes, "V")
    }
  }

  @JvmInline
  value class InvokableMethod(val method: Method) : Invokable {
    override val parameterTypes: Array<Class<*>>
      get() = method.parameterTypes

    override val parameterAnnotations: Array<Array<Annotation>>
      get() = method.parameterAnnotations

    override val jvmMethodSignature: String
      get() = method.jvmMethodSignature

    override fun setAccessible() {
      method.isAccessible = true
    }

    override fun defaultsSignature(boxedParameterTypes: List<Class<*>?>): String {
      // Need to add $default to the end of the method name
      // ktlint doesn't support multi-dollar prefixes
      @Suppress("CanConvertToMultiDollarString") val name = "${method.name}\$default"
      return buildDefaultsSignature(
        name,
        parameterTypes,
        boxedParameterTypes,
        method.returnType.descriptor,
      )
    }
  }
}

/**
 * Builds the signature of the synthetic defaults executable for the executable [name] with
 * [parameterTypes] and the return type descriptor [suffix].
 *
 * Kotlin makes an executable synthetic, with a trailing `DefaultConstructorMarker` parameter, when
 * it takes inline value class parameters. The defaults variant of that executable has only one
 * marker, after the masks. So this drops an existing trailing marker before it appends the masks
 * and the marker, and does not count the marker as a parameter for the masks.
 *
 * The defaults executable keeps some inline value class parameters boxed. [boxedParameterTypes]
 * gives those types. See [boxedDefaultsParameterType].
 */
private fun buildDefaultsSignature(
  name: String,
  parameterTypes: Array<Class<*>>,
  boxedParameterTypes: List<Class<*>?>,
  suffix: String,
): String {
  val hasMarker = parameterTypes.lastOrNull() == DEFAULT_CONSTRUCTOR_MARKER
  val realParameterCount =
    if (hasMarker) {
      parameterTypes.size - 1
    } else {
      parameterTypes.size
    }
  val maskParamsToAdd = (realParameterCount + 31) / 32
  return buildString {
    append(name)
    append('(')
    for (i in 0 until realParameterCount) {
      append((boxedParameterTypes.getOrNull(i) ?: parameterTypes[i]).descriptor)
    }
    repeat(maskParamsToAdd) { append("I") }
    append(DEFAULT_CONSTRUCTOR_SIGNATURE)
    append(')')
    append(suffix)
  }
}
