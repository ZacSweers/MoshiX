// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.reflect

import com.squareup.moshi.Json
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import com.squareup.moshi.internal.NullSafeJsonAdapter
import com.squareup.moshi.internal.Util
import com.squareup.moshi.internal.Util.generatedAdapter
import com.squareup.moshi.internal.Util.missingProperty
import com.squareup.moshi.internal.Util.resolve
import com.squareup.moshi.internal.Util.unexpectedNull
import com.squareup.moshi.rawType
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.Type
import kotlin.metadata.ClassKind
import kotlin.metadata.KmClass
import kotlin.metadata.KmFlexibleTypeUpperBound
import kotlin.metadata.KmProperty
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

/** Reference types that Moshi writes as a JSON string, number, boolean, or array. */
private val NON_OBJECT_TYPES: Set<Class<*>> =
  setOf(
    String::class.java,
    Boolean::class.javaObjectType,
    Byte::class.javaObjectType,
    Char::class.javaObjectType,
    Double::class.javaObjectType,
    Float::class.javaObjectType,
    Int::class.javaObjectType,
    Long::class.javaObjectType,
    Short::class.javaObjectType,
    Collection::class.java,
    List::class.java,
    Set::class.java,
  )

/**
 * Placeholder value used when a field is absent from the JSON. Note that this code distinguishes
 * between absent values and present-but-null values.
 */
internal val ABSENT_VALUE = Any()

/**
 * Encodes an inline value class as the JSON value of its underlying property, like
 * kotlinx.serialization. Decoding reads that value and passes it to the primary constructor.
 *
 * A `null` underlying value is written as a JSON `null`. The `nullSafe()` wrapper reads that back
 * as a `null` reference. [KotlinJsonAdapter] turns it back into an instance for a non-null
 * property. See [nullUnderlyingInstanceFactory].
 */
internal class InlineValueClassJsonAdapter<T>(
  private val constructor: KtConstructor,
  internal val binding: KotlinJsonAdapter.Binding<T, Any?>,
) : JsonAdapter<T>() {

  override fun fromJson(reader: JsonReader): T {
    val value = binding.adapter.fromJson(reader)
    if (value == null && !binding.property.km.returnType.isNullable) {
      throw unexpectedNull(binding.property.name, binding.jsonName, reader)
    }
    return constructor.callBy(IndexedParameterMap(constructor.parameters, arrayOf(value)))
  }

  override fun toJson(writer: JsonWriter, value: T?) {
    if (value == null) {
      throw NullPointerException("value == null")
    }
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
        // A JSON null is the bare form of an inline value class instance whose underlying value
        // is null.
        val nullUnderlyingInstance =
          binding.nullUnderlyingInstance
            ?: throw unexpectedNull(binding.property.name, binding.jsonName, reader)
        values[propertyIndex] = nullUnderlyingInstance()
      }
    }
    reader.endObject()

    // Confirm all parameters are present, optional, or nullable.
    for (i in 0 until constructorSize) {
      if (values[i] === ABSENT_VALUE) {
        val param = constructor.parameters[i]
        if (!param.declaresDefaultValue) {
          if (param.isNullable) {
            values[i] = null // Replace absent with null.
          } else {
            // Moshi leaves a null value out of the JSON by default, and a JSON null is the bare
            // form of an inline value class instance whose underlying value is null. So an absent
            // value reads as that instance.
            val nullUnderlyingInstance =
              allBindings[i]?.nullUnderlyingInstance
                ?: throw missingProperty(
                  constructor.parameters[i].name,
                  allBindings[i]?.jsonName,
                  reader,
                )
            values[i] = nullUnderlyingInstance()
          }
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
    /**
     * Creates the value to use when a non-null property reads a JSON `null` or has no value in the
     * JSON, or null if those are errors. See [nullUnderlyingInstanceFactory].
     */
    val nullUnderlyingInstance: (() -> Any)? = null,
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

      // Box the underlying value of an inline value class. A null value of a nullable property is
      // a null property. A null value of a non-null property is a null underlying value, like
      // `Label(null)`, so it is boxed too.
      val boxer = property.readBoxer
      return if (boxer != null && (rawValue != null || !property.km.returnType.isNullable)) {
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

/** A property and the class that declares it. [kmClass] is the metadata of [declaringClass]. */
private class DeclaredProperty(
  val km: KmProperty,
  val declaringClass: Class<*>,
  val kmClass: KmClass,
) {
  /**
   * Returns the declared type of this property with its type arguments if it is a generic inline
   * value class, or null. [boxer] is the `box-impl` function of the property's inline value class.
   */
  fun genericValueClassType(boxer: Method?): Type? {
    val valueClass = boxer?.declaringClass ?: return null
    if (valueClass.typeParameters.isEmpty()) {
      return null
    }
    return km.returnType.toJavaType(declaringClass.classLoader) { id ->
      typeVariableOf(declaringClass, kmClass, id)
    }
  }
}

/**
 * A [JsonAdapter.Factory] that reads and writes Kotlin classes with Kotlin metadata.
 *
 * If [inlineValueClasses] is true, an inline value class is read and written as its underlying
 * value, like kotlinx.serialization. `Name("Alex")` is `"Alex"`. If it is false, an inline value
 * class is read and written as a JSON object, like MoshiX 0.39.1 and earlier. `Name("Alex")` is
 * `{"value":"Alex"}`. The false setting is a temporary aid for migration and will be removed in a
 * later release.
 */
public class MetadataKotlinJsonAdapterFactory(private val inlineValueClasses: Boolean) :
  JsonAdapter.Factory {

  /** Creates a factory that writes inline value classes as their underlying value. */
  public constructor() : this(inlineValueClasses = true)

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

    // Each property with the class that declares it, which owns the type parameters that the
    // property's type can use.
    val allPropertiesSequence =
      kmClass.properties.asSequence().map { DeclaredProperty(it, rawType, kmClass) } +
        generateSequence(rawType) { it.superclass }
          .mapNotNull { declaringClass ->
            declaringClass.header()?.toKmClass()?.let { declaringClass to it }
          }
          .flatMap { (declaringClass, declaringKmClass) ->
            declaringKmClass.properties.asSequence().map {
              DeclaredProperty(it, declaringClass, declaringKmClass)
            }
          }
          .filterNot {
            it.km.visibility == Visibility.PRIVATE || it.km.visibility == Visibility.PRIVATE_TO_THIS
          }
          .filter { it.km.isVar }

    val signatureSearcher = JvmSignatureSearcher(rawType)
    val bindingsByName = LinkedHashMap<String, KotlinJsonAdapter.Binding<Any, Any?>>()
    val parametersByName = ktConstructor.parameters.associateBy { it.name }

    for (declaredProperty in allPropertiesSequence.distinctBy { it.km.name }) {
      val property = declaredProperty.km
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
          declaredProperty.declaringClass.classLoader,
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
          valueClassType = declaredProperty.genericValueClassType(propertyValueClassBoxer),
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
      val jsonQualifiers = Util.jsonAnnotations(allAnnotations.toTypedArray())
      val adapter = moshi.adapter<Any?>(resolvedPropertyType, jsonQualifiers, property.name)

      // A JSON `null` stands for an instance only if the property's class is written as a bare
      // value. A qualified property has a custom adapter. This factory's object-form adapter is
      // used for an inline value class whose underlying property is transient or ignored.
      val writesObject = (adapter as? NullSafeJsonAdapter<*>)?.delegate() is KotlinJsonAdapter<*>
      val nullUnderlyingInstance =
        if (inlineValueClasses && jsonQualifiers.isEmpty() && !writesObject) {
          nullUnderlyingInstanceFactory(
            property.returnType,
            declaredProperty.declaringClass.classLoader,
          )
        } else {
          null
        }
      bindingsByName[property.name] =
        KotlinJsonAdapter.Binding(
          name,
          jsonAnnotation?.name ?: name,
          adapter,
          ktProperty,
          nullUnderlyingInstance = nullUnderlyingInstance,
        )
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
    // The underlying property of an inline value class that is written as a bare value. If the
    // property is transient or ignored, there is no value to write, so the class keeps the object
    // form.
    val inlineBinding =
      if (inlineValueClasses && kmClass.isInlineValueClass) {
        bindings.firstOrNull()
      } else {
        null
      }
    if (inlineBinding != null) {
      // moshi-sealed writes the type label into the JSON object of the underlying value.
      val labelKeys = rawType.sealedLabelKeys()
      if (labelKeys.isNotEmpty()) {
        val problem = inlineBinding.typeLabelProblem(labelKeys)
        require(problem == null) {
          "Sealed subtype ${rawType.name} is an inline value class, so its type label is written into the JSON object of its underlying value. The underlying value $problem. Use a class that is not inline, or pass inlineValueClasses = false to MetadataKotlinJsonAdapterFactory."
        }
      }
      return InlineValueClassJsonAdapter<Any>(ktConstructor, inlineBinding).nullSafe()
    }
    val options = JsonReader.Options.of(*nonIgnoredBindings.map { it.name }.toTypedArray())
    return KotlinJsonAdapter(ktConstructor, bindings, nonIgnoredBindings, options).nullSafe()
  }

  /**
   * Returns why the JSON of this underlying property can't hold a moshi-sealed type label with one
   * of [labelKeys], or null if no problem is known. The result completes "The underlying value
   * ...".
   *
   * If a custom adapter doesn't write a JSON object, writing fails later.
   */
  private fun KotlinJsonAdapter.Binding<*, *>.typeLabelProblem(labelKeys: Set<String>): String? {
    // A qualified property has a custom adapter.
    if (Util.jsonAnnotations(property.annotations.toTypedArray()).isNotEmpty()) {
      return null
    }
    if (property.km.returnType.isNullable) {
      return "can be null"
    }
    // Another inline value class is written as its own underlying value.
    val delegate = (adapter as? NullSafeJsonAdapter<*>)?.delegate()
    if (delegate is InlineValueClassJsonAdapter<*>) {
      return delegate.binding.typeLabelProblem(labelKeys)
    }
    val rawType = property.javaType.rawType
    if (rawType == Map::class.java) {
      return "is a map, which would read the label back as an entry"
    }
    if (rawType.isPrimitive || rawType.isArray || rawType.isEnum || rawType in NON_OBJECT_TYPES) {
      return "is not written as a JSON object"
    }
    val labelKey = rawType.sealedLabelKey()
    if (labelKey != null && labelKey in labelKeys) {
      return "is a sealed type that already has a type label with the key '$labelKey'"
    }
    return null
  }

  /** Returns the key in `@JsonClass(generator = "sealed:<key>")`, or null if there is none. */
  private fun Class<*>.sealedLabelKey(): String? {
    return getAnnotation(JsonClass::class.java)
      ?.generator
      ?.takeIf { it.startsWith("sealed:") }
      ?.removePrefix("sealed:")
  }

  /** Returns the label key of each moshi-sealed supertype of this class. */
  private fun Class<*>.sealedLabelKeys(): Set<String> {
    return listOfNotNull(superclass, *interfaces).flatMapTo(mutableSetOf()) {
      it.sealedLabelKeys() + setOfNotNull(it.sealedLabelKey())
    }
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
