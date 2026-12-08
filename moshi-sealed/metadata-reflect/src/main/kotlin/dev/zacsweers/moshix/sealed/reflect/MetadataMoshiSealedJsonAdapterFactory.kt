// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.sealed.reflect

import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.adapters.PolymorphicJsonAdapterFactory
import com.squareup.moshi.rawType
import dev.zacsweers.moshix.sealed.annotations.DefaultNull
import dev.zacsweers.moshix.sealed.annotations.DefaultObject
import dev.zacsweers.moshix.sealed.annotations.FallbackJsonAdapter
import dev.zacsweers.moshix.sealed.annotations.NestedSealed
import dev.zacsweers.moshix.sealed.annotations.TypeLabel
import dev.zacsweers.moshix.sealed.runtime.internal.InlineSubtypeJsonAdapter
import dev.zacsweers.moshix.sealed.runtime.internal.ObjectJsonAdapter
import dev.zacsweers.moshix.sealed.runtime.internal.Util.fallbackAdapter
import java.lang.reflect.Type
import kotlin.metadata.ClassKind
import kotlin.metadata.ClassName
import kotlin.metadata.KmClass
import kotlin.metadata.Modality
import kotlin.metadata.isValue
import kotlin.metadata.jvm.KotlinClassMetadata
import kotlin.metadata.jvm.Metadata
import kotlin.metadata.kind
import kotlin.metadata.modality

/** Classes annotated with this are eligible for this adapter. */
private val KOTLIN_METADATA = Metadata::class.java

private val UNSET = Any()

public class MetadataMoshiSealedJsonAdapterFactory : JsonAdapter.Factory {
  override fun create(type: Type, annotations: Set<Annotation>, moshi: Moshi): JsonAdapter<*>? {
    if (annotations.isNotEmpty()) {
      return null
    }
    val rawType = type.rawType
    if (!rawType.isAnnotationPresent(KOTLIN_METADATA)) return null

    rawType.getAnnotation(JsonClass::class.java)?.let { jsonClass ->
      val labelKey = jsonClass.labelKey() ?: return null
      val kmClass = checkNotNull(rawType.header()?.toKmClass())

      if (kmClass.modality != Modality.SEALED) {
        return null
      }

      // If this is a nested sealed type of a moshi-sealed parent, defer to the parent
      if (rawType.getAnnotation(NestedSealed::class.java) != null) {
        val supertypes: List<Class<*>> = listOfNotNull(rawType.superclass, *rawType.interfaces)
        val parentLabelKey =
          supertypes.firstNotNullOfOrNull { supertype ->
            supertype.getAnnotation(JsonClass::class.java)?.labelKey()
          } ?: error("No JsonClass-annotated sealed supertype found for $rawType")
        check(parentLabelKey != labelKey) {
          "@NestedSealed-annotated subtype $rawType is inappropriately annotated with @JsonClass(generator = \"sealed:$labelKey\")."
        }
      }

      // Pull out the default instance as necessary
      // Possible cases:
      //   - No default (error if missing at runtime)
      //   - Null default
      //   - Object default
      var defaultObjectInstance: Any? = UNSET
      if (rawType.isAnnotationPresent(DefaultNull::class.java)) {
        defaultObjectInstance = null
      }
      var fallbackAdapter: JsonAdapter<Any>? = null
      val fallbackJsonAdapterAnnotation = rawType.getAnnotation(FallbackJsonAdapter::class.java)
      if (fallbackJsonAdapterAnnotation != null) {
        val clazz = fallbackJsonAdapterAnnotation.value
        // Find a constructor we can use
        fallbackAdapter = moshi.fallbackAdapter(clazz.java)
      }

      val objectSubtypes = mutableMapOf<Class<*>, Any>()
      val labels = mutableMapOf<String, Class<*>>()
      for (sealedSubclassName in kmClass.sealedSubclasses) {
        val sealedSubclass = sealedSubclassName.toJavaClass()
        val kmSealedSubclass = checkNotNull(sealedSubclass.header()?.toKmClass())
        val isObject = kmSealedSubclass.kind == ClassKind.OBJECT

        val isAnnotatedDefaultObject = sealedSubclass.isAnnotationPresent(DefaultObject::class.java)
        if (isAnnotatedDefaultObject) {
          if (!isObject) {
            error("Must be an object type to use as a @DefaultObject: $sealedSubclass")
          } else if (defaultObjectInstance === UNSET && fallbackAdapter == null) {
            defaultObjectInstance = sealedSubclass.objectInstance()
          } else {
            if (defaultObjectInstance == null || fallbackAdapter == null) {
              error(
                "Only one of @DefaultNull, @DefaultObject, and @FallbackJsonAdapter: $sealedSubclass"
              )
            } else {
              error(
                "Can only have one @DefaultObject: $sealedSubclass and ${defaultObjectInstance.javaClass} are both annotated"
              )
            }
          }
        } else {
          walkTypeLabels(sealedSubclass, labelKey, labels, objectSubtypes)
          check(sealedSubclass.typeParameters.isEmpty()) {
            "Moshi-sealed subtypes cannot be generic: $sealedSubclass"
          }
        }
      }

      val delegateMoshi =
        if (objectSubtypes.isEmpty()) {
          moshi
        } else {
          moshi
            .newBuilder()
            .apply {
              for ((subtype, instance) in objectSubtypes) {
                add(subtype, ObjectJsonAdapter(instance))
              }
            }
            .build()
        }

      @Suppress("UNCHECKED_CAST")
      val seed = PolymorphicJsonAdapterFactory.of(rawType as Class<Any>?, labelKey)
      val polymorphicFactory =
        labels.entries
          .fold(seed) { factory, (label, subtype) -> factory.withSubtype(subtype, label) }
          .let { factory ->
            if (defaultObjectInstance !== UNSET) {
              factory.withDefaultValue(defaultObjectInstance)
            } else if (fallbackAdapter != null) {
              factory.withFallbackJsonAdapter(fallbackAdapter)
            } else {
              factory
            }
          }

      val polymorphicAdapter = polymorphicFactory.create(rawType, annotations, delegateMoshi)
      // Inline value class subtypes may be written as bare values with no type label.
      // InlineSubtypeJsonAdapter explains why.
      val inlineSubtypes =
        labels.values.filter { it.header()?.toKmClass()?.isInlineValueClass == true }
      return if (inlineSubtypes.isEmpty()) {
        polymorphicAdapter
      } else {
        @Suppress("UNCHECKED_CAST")
        InlineSubtypeJsonAdapter(
          polymorphicAdapter as JsonAdapter<Any>,
          delegateMoshi,
          *inlineSubtypes.toTypedArray(),
        )
      }
    }

    return null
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

/**
 * Returns true if this is an inline value class. Kotlin metadata only records an underlying
 * property for inline value classes.
 */
private val KmClass.isInlineValueClass: Boolean
  get() = isValue && inlineClassUnderlyingPropertyName != null

private fun JsonClass.labelKey(): String? =
  if (generator.startsWith("sealed:")) {
    generator.removePrefix("sealed:")
  } else {
    null
  }

private fun ClassName.toJavaClass(): Class<*> {
  return Class.forName(replace(".", "$").replace("/", "."))
}

private fun Class<*>.objectInstance(): Any {
  return getDeclaredField("INSTANCE").get(null)
}

private fun walkTypeLabels(
  subtype: Class<*>,
  labelKey: String,
  labels: MutableMap<String, Class<*>>,
  objectSubtypes: MutableMap<Class<*>, Any>,
) {
  // If it's sealed, check if it's inheriting from our existing type or a separate/new branching off
  // point
  val subtypeKmClass =
    subtype.header()?.toKmClass()
      ?: error("Cannot decode Metadata for $subtype. Is it not a Kotlin class?")
  if (subtypeKmClass.modality == Modality.SEALED) {
    val jsonClass = subtype.getAnnotation(JsonClass::class.java)
    if (jsonClass != null && jsonClass.generator.startsWith("sealed:")) {
      val sealedTypeDiscriminator = jsonClass.generator.removePrefix("sealed:")
      // Redundant case
      if (labelKey == sealedTypeDiscriminator) {
        error(
          "Sealed subtype $subtype is redundantly annotated with @JsonClass(generator = " +
            "\"sealed:$sealedTypeDiscriminator\")."
        )
      }
    }

    if (subtype.isAnnotationPresent(TypeLabel::class.java)) {
      // It's a different type, allow it to be used as a label and branch off from here.
      addLabelKeyForType(subtype, subtypeKmClass, labels, objectSubtypes, skipJsonClassCheck = true)
    } else {
      // Recurse, inheriting the top type
      for (nested in subtypeKmClass.sealedSubclasses.map { it.toJavaClass() }) {
        walkTypeLabels(nested, labelKey, labels, objectSubtypes)
      }
    }
  } else {
    addLabelKeyForType(
      subtype,
      subtypeKmClass,
      labels,
      objectSubtypes,
      skipJsonClassCheck = subtypeKmClass.kind == ClassKind.OBJECT,
    )
  }
}

private fun addLabelKeyForType(
  sealedSubclass: Class<*>,
  subtypeKmClass: KmClass,
  labels: MutableMap<String, Class<*>>,
  objectSubtypes: MutableMap<Class<*>, Any>,
  skipJsonClassCheck: Boolean = false,
) {
  // Regular subtype, read its label
  val labelAnnotation =
    checkNotNull(sealedSubclass.getAnnotation(TypeLabel::class.java)) {
      "Sealed subtypes must be annotated with @TypeLabel to define their label $sealedSubclass"
    }

  val label = labelAnnotation.label
  labels.put(label, sealedSubclass)?.let { prev ->
    error("Duplicate label '$label' defined for $sealedSubclass and $prev.")
  }
  for (alternate in labelAnnotation.alternateLabels) {
    labels.put(alternate, sealedSubclass)?.let { prev ->
      error("Duplicate alternate label '$alternate' defined for $sealedSubclass and $prev.")
    }
  }
  if (subtypeKmClass.kind == ClassKind.OBJECT) {
    objectSubtypes[sealedSubclass] = sealedSubclass.objectInstance()
  }
  check(
    skipJsonClassCheck || sealedSubclass.getAnnotation(JsonClass::class.java)?.labelKey() == null
  ) {
    "Sealed subtype $sealedSubclass is annotated with @JsonClass(generator = \"sealed:...\") and @TypeLabel."
  }
}
