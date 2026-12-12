// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.reflect

import com.squareup.moshi.Json
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import com.squareup.moshi.internal.Util
import com.squareup.moshi.internal.Util.generatedAdapter
import com.squareup.moshi.internal.Util.missingProperty
import com.squareup.moshi.internal.Util.resolve
import com.squareup.moshi.internal.Util.unexpectedNull
import com.squareup.moshi.rawType
import java.lang.reflect.Modifier
import java.lang.reflect.Type
import kotlin.metadata.ClassKind
import kotlin.metadata.KmClass
import kotlin.metadata.KmFlexibleTypeUpperBound
import kotlin.metadata.KmType
import kotlin.metadata.KmTypeProjection
import kotlin.metadata.Modality
import kotlin.metadata.Visibility
import kotlin.metadata.isInner
import kotlin.metadata.isNullable
import kotlin.metadata.isVar
import kotlin.metadata.jvm.KotlinClassMetadata
import kotlin.metadata.jvm.Metadata
import kotlin.metadata.kind
import kotlin.metadata.modality
import kotlin.metadata.visibility

/** Classes annotated with this are eligible for this adapter. */
private val KOTLIN_METADATA = Metadata::class.java

/**
 * Placeholder value used when a field is absent from the JSON. Note that this code distinguishes
 * between absent values and present-but-null values.
 */
internal val ABSENT_VALUE = Any()

/**
 * Encodes an inline value class as the JSON value of its single underlying property, like
 * kotlinx.serialization. Decoding reads that value and passes it to the primary constructor.
 *
 * A `null` underlying value is written as JSON `null`. The `nullSafe()` wrapper reads that back as
 * a `null` instance, so a value class that wraps a nullable type does not round-trip `Label(null)`.
 */
internal class InlineValueClassJsonAdapter<T>(
  private val constructor: KtConstructor,
  private val binding: KotlinJsonAdapter.Binding<T, Any?>,
) : JsonAdapter<T>() {

  override fun fromJson(reader: JsonReader): T {
    val value = binding.adapter.fromJson(reader)
    if (value == null && !binding.property.km.returnType.isNullable) {
      throw unexpectedNull(binding.property.name, binding.jsonName, reader)
    }
    return constructor.callBy(IndexedParameterMap(constructor.parameters, arrayOf(value)))
  }

  override fun toJson(writer: JsonWriter, value: T?) {
    if (value == null) throw NullPointerException("value == null")
    binding.adapter.toJson(writer, binding.get(value))
  }

  override fun toString() = "InlineValueClassJsonAdapter(${constructor.type.canonicalName})"
}

/**
 * This class encodes Kotlin classes using their properties. It decodes them by first invoking the
 * constructor, and then by setting any additional properties that exist, if any.
 */
internal class KotlinJsonAdapter<T>(
  private val constructor: KtConstructor,
  private val allBindings: List<Binding<T, Any?>?>,
  private val nonIgnoredBindings: List<Binding<T, Any?>>,
  private val options: JsonReader.Options,
) : JsonAdapter<T>() {

  override fun fromJson(reader: JsonReader): T {
    val constructorSize = constructor.parameters.size

    // Read each value into its slot in the array.
    val values = Array<Any?>(allBindings.size) { ABSENT_VALUE }
    reader.beginObject()
    while (reader.hasNext()) {
      val index = reader.selectName(options)
      if (index == -1) {
        reader.skipName()
        reader.skipValue()
        continue
      }
      val binding = nonIgnoredBindings[index]

      val propertyIndex = binding.propertyIndex
      if (values[propertyIndex] !== ABSENT_VALUE) {
        throw JsonDataException("Multiple values for '${binding.property.name}' at ${reader.path}")
      }

      values[propertyIndex] = binding.adapter.fromJson(reader)

      if (values[propertyIndex] == null && !binding.property.km.returnType.isNullable) {
        throw unexpectedNull(binding.property.name, binding.jsonName, reader)
      }
    }
    reader.endObject()

    // Confirm all parameters are present, optional, or nullable.
    for (i in 0 until constructorSize) {
      if (values[i] === ABSENT_VALUE) {
        val param = constructor.parameters[i]
        if (!param.declaresDefaultValue) {
          if (!param.isNullable) {
            throw missingProperty(constructor.parameters[i].name, allBindings[i]?.jsonName, reader)
          }
          values[i] = null // Replace absent with null.
        }
      }
    }

    // Call the constructor using a Map so that absent optionals get defaults.
    val result = constructor.callBy<T>(IndexedParameterMap(constructor.parameters, values))

    // Set remaining properties.
    for (i in constructorSize until allBindings.size) {
      val binding = allBindings[i]!!
      val value = values[i]
      binding.set(result, value)
    }

    return result
  }

  override fun toJson(writer: JsonWriter, value: T?) {
    if (value == null) throw NullPointerException("value == null")

    writer.beginObject()
    for (binding in allBindings) {
      if (binding == null) continue // Skip constructor parameters that aren't properties.

      writer.name(binding.name)
      binding.adapter.toJson(writer, binding.get(value))
    }
    writer.endObject()
  }

  override fun toString() = "KotlinJsonAdapter(${constructor.type.canonicalName})"

  data class Binding<K, P>(
    val name: String,
    val jsonName: String,
    val adapter: JsonAdapter<P>,
    val property: KtProperty,
    val propertyIndex: Int = property.parameter?.index ?: -1,
  ) {

    fun get(value: K): Any? {
      val rawValue =
        if (property.jvmGetter != null) {
          property.jvmGetter.invoke(value)
        } else if (property.jvmField != null) {
          property.jvmField.get(value)
        } else {
          error("Could not get JVM field or invoke JVM getter for property '$name'")
        }

      // Box the underlying value of an inline value class
      val boxer = property.readBoxer
      return if (boxer != null && rawValue != null) {
        boxer.invoke(null, rawValue)
      } else {
        rawValue
      }
    }

    fun set(result: K, value: P) {
      if (value !== ABSENT_VALUE) {
        // Unbox an inline value class if the setter takes its underlying value
        val unboxer = property.writeUnboxer
        val actualValue =
          if (unboxer != null && value != null) {
            unboxer.invoke(value)
          } else {
            value
          }

        val setter = property.jvmSetter
        if (setter != null) {
          setter.invoke(result, actualValue)
          return
        }
        property.jvmField?.set(result, actualValue)
      }
    }
  }
}

public class MetadataKotlinJsonAdapterFactory : JsonAdapter.Factory {
  override fun create(type: Type, annotations: Set<Annotation>, moshi: Moshi): JsonAdapter<*>? {
    if (annotations.isNotEmpty()) return null

    val rawType = type.rawType
    if (rawType.isInterface) return null
    if (rawType.isEnum) return null
    if (!rawType.isAnnotationPresent(KOTLIN_METADATA)) return null
    if (Util.isPlatformType(rawType)) return null
    try {
      val generatedAdapter = generatedAdapter(moshi, type, rawType)
      if (generatedAdapter != null) {
        return generatedAdapter
      }
    } catch (e: RuntimeException) {
      if (e.cause !is ClassNotFoundException) {
        throw e
      }
      // Fall back to a reflective adapter when the generated adapter is not found.
    }

    require(!rawType.isLocalClass) {
      "Cannot serialize local class or object expression ${rawType.name}"
    }

    require(!rawType.isAnonymousClass) { "Cannot serialize anonymous class ${rawType.name}" }

    val kmClass = rawType.header()?.toKmClass() ?: return null

    require(kmClass.modality != Modality.ABSTRACT) {
      "Cannot serialize abstract class ${rawType.name}"
    }
    require(!kmClass.isInner) { "Cannot serialize inner class ${rawType.name}" }
    require(kmClass.kind != ClassKind.OBJECT) {
      "Cannot serialize object declaration ${rawType.name}"
    }
    require(kmClass.kind != ClassKind.COMPANION_OBJECT) {
      "Cannot serialize companion object declaration ${rawType.name}"
    }
    require(kmClass.modality != Modality.SEALED) {
      "Cannot reflectively serialize sealed class ${rawType.name}. Please register an adapter."
    }

    val ktConstructor = KtConstructor.primary(rawType, kmClass) ?: return null

    val allPropertiesSequence =
      kmClass.properties.asSequence() +
        generateSequence(rawType) { it.superclass }
          .mapNotNull { it.header()?.toKmClass() }
          .flatMap { it.properties.asSequence() }
          .filterNot {
            it.visibility == Visibility.PRIVATE || it.visibility == Visibility.PRIVATE_TO_THIS
          }
          .filter { it.isVar }

    val signatureSearcher = JvmSignatureSearcher(rawType)
    val bindingsByName = LinkedHashMap<String, KotlinJsonAdapter.Binding<Any, Any?>>()
    val parametersByName = ktConstructor.parameters.associateBy { it.name }

    for (property in allPropertiesSequence.distinctBy { it.name }) {
      val propertyField = signatureSearcher.field(property)
      val ktParameter = parametersByName[property.name]

      if (ktParameter != null) {
        require(ktParameter.km.type valueEquals property.returnType) {
          "'${property.name}' has a constructor parameter of type ${ktParameter.km.type.canonicalName} but a property of type ${property.returnType.canonicalName}."
        }
      }

      if (!property.isVar && ktParameter == null) continue

      val getterMethod = signatureSearcher.getter(property)
      val setterMethod = signatureSearcher.setter(property)
      val annotationsMethod = signatureSearcher.syntheticMethodForAnnotations(property)

      // Check if the property's return type is an inline value class. KtProperty checks the JVM
      // type of each accessor, so pass no JVM type here.
      val (propertyValueClassBoxer, propertyValueClassUnboxer) =
        KmExecutable.findValueClassMethods(
          property.returnType.classifier,
          rawType.classLoader,
          jvmType = null,
        )

      val ktProperty =
        KtProperty(
          km = property,
          jvmField = propertyField,
          jvmGetter = getterMethod,
          jvmSetter = setterMethod,
          jvmAnnotationsMethod = annotationsMethod,
          parameter = ktParameter,
          valueClassBoxer = propertyValueClassBoxer,
          valueClassUnboxer = propertyValueClassUnboxer,
        )
      val allAnnotations = ktProperty.annotations.toMutableList()
      val jsonAnnotation = allAnnotations.filterIsInstance<Json>().firstOrNull()

      val isIgnored =
        Modifier.isTransient(propertyField?.modifiers ?: 0) || jsonAnnotation?.ignore == true

      if (isIgnored) {
        ktParameter?.run {
          require(declaresDefaultValue) {
            "No default value for transient/ignored constructor parameter '$name' on type '${rawType.canonicalName}'"
          }
        }
        continue
      }

      val name = jsonAnnotation?.name ?: property.name
      val resolvedPropertyType = resolve(type, rawType, ktProperty.javaType)
      val adapter =
        moshi.adapter<Any?>(
          resolvedPropertyType,
          Util.jsonAnnotations(allAnnotations.toTypedArray()),
          property.name,
        )

      bindingsByName[property.name] =
        KotlinJsonAdapter.Binding(name, jsonAnnotation?.name ?: name, adapter, ktProperty)
    }

    val bindings = ArrayList<KotlinJsonAdapter.Binding<Any, Any?>?>()

    for (parameter in ktConstructor.parameters) {
      val binding = bindingsByName.remove(parameter.name)
      require(binding != null || parameter.declaresDefaultValue) {
        "No property for required constructor parameter '${parameter.name}' on type '${rawType.canonicalName}'"
      }
      bindings += binding
    }

    var index = bindings.size
    for (bindingByName in bindingsByName) {
      bindings += bindingByName.value.copy(propertyIndex = index++)
    }

    val nonIgnoredBindings = bindings.filterNotNull()
    // Inline value classes are written as their underlying value, like kotlinx.serialization. If
    // the underlying property is transient or ignored, fall back to the object form.
    val inlineBinding = nonIgnoredBindings.singleOrNull()?.takeIf { kmClass.isInlineValueClass }
    if (inlineBinding != null) {
      return InlineValueClassJsonAdapter(ktConstructor, inlineBinding).nullSafe()
    }
    val options = JsonReader.Options.of(*nonIgnoredBindings.map { it.name }.toTypedArray())
    return KotlinJsonAdapter(ktConstructor, bindings, nonIgnoredBindings, options).nullSafe()
  }

  private infix fun KmType?.valueEquals(other: KmType?): Boolean {
    return when {
      this === other -> true

      this != null && other != null -> {
        // Note we don't check abbreviatedType because typealiases and their backing types are equal
        // for our purposes.
        arguments valueEquals other.arguments &&
          classifier == other.classifier &&
          isNullable == other.isNullable &&
          flexibleTypeUpperBound valueEquals other.flexibleTypeUpperBound &&
          outerType valueEquals other.outerType
      }

      else -> false
    }
  }

  private infix fun List<KmTypeProjection>.valueEquals(other: List<KmTypeProjection>): Boolean {
    // check collections aren't same
    if (this !== other) {
      // fast check of sizes
      if (this.size != other.size) return false

      // check this and other contains same elements at position
      for (i in indices) {
        if (!(get(i) valueEquals other[i])) {
          return false
        }
      }
    }
    // collections are same or they contain same elements with same order
    return true
  }

  private infix fun KmTypeProjection?.valueEquals(other: KmTypeProjection?): Boolean {
    return when {
      this === other -> true

      this != null && other != null -> {
        variance == other.variance && type valueEquals other.type
      }

      else -> false
    }
  }

  private infix fun KmFlexibleTypeUpperBound?.valueEquals(
    other: KmFlexibleTypeUpperBound?
  ): Boolean {
    return when {
      this === other -> true

      this != null && other != null -> {
        typeFlexibilityId == other.typeFlexibilityId && type valueEquals other.type
      }

      else -> false
    }
  }

  private fun Class<*>.header(): Metadata? {
    val metadata = getAnnotation(KOTLIN_METADATA) ?: return null
    return with(metadata) {
      Metadata(
        kind = kind,
        metadataVersion = metadataVersion,
        data1 = data1,
        data2 = data2,
        extraString = extraString,
        packageName = packageName,
        extraInt = extraInt,
      )
    }
  }

  private fun Metadata.toKmClass(): KmClass? {
    val classMetadata = KotlinClassMetadata.readLenient(this)
    if (classMetadata !is KotlinClassMetadata.Class) {
      return null
    }

    return classMetadata.kmClass
  }
}
