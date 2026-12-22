// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package com.squareup.moshi.kotlin

import com.google.common.truth.Truth.assertThat
import com.squareup.moshi.FromJson
import com.squareup.moshi.Json
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonQualifier
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import com.squareup.moshi.ToJson
import com.squareup.moshi.Types
import com.squareup.moshi.adapter
import java.lang.reflect.Type
import kotlin.annotation.AnnotationRetention.RUNTIME
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import org.intellij.lang.annotations.Language
import org.junit.Assert.fail
import org.junit.Assume.assumeFalse
import org.junit.Test

class DualKotlinTest {

  @Suppress("UNCHECKED_CAST") private val moshi = Moshi.Builder().build()

  @Test
  fun requiredValueAbsent() {
    val jsonAdapter = moshi.adapter<RequiredValueAbsent>()

    try {
      // language=JSON
      jsonAdapter.fromJson("""{"a":4}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().isEqualTo("Required value 'b' missing at $")
    }
  }

  @JsonClass(generateAdapter = true) class RequiredValueAbsent(val a: Int = 3, val b: Int)

  // moshi-IR exclusive!
  @Test
  fun multipleRequiredValuesAbsent() {
    val jsonAdapter = moshi.adapter<RequiredValuesAbsent>()

    try {
      // language=JSON
      jsonAdapter.fromJson("""{"a":4}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected)
        .hasMessageThat()
        .isEqualTo(
          """
          Required value 'b' missing at $
          Required value 'c' missing at $
          """
            .trimIndent()
        )
    }
  }

  @JsonClass(generateAdapter = true)
  class RequiredValuesAbsent(val a: Int = 3, val b: Int, val c: Int)

  @Test
  fun requiredValueWithDifferentJsonNameAbsent() {
    val jsonAdapter = moshi.adapter<RequiredValueWithDifferentJsonNameAbsent>()

    try {
      // language=JSON
      jsonAdapter.fromJson("""{"a":4}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected)
        .hasMessageThat()
        .isEqualTo("Required value 'b' (JSON name 'bPrime') missing at \$")
    }
  }

  @JsonClass(generateAdapter = true)
  class RequiredValueWithDifferentJsonNameAbsent(var a: Int = 3, @Json(name = "bPrime") var b: Int)

  @Test
  fun nonNullPropertySetToNullFailsWithJsonDataException() {
    val jsonAdapter = moshi.adapter<HasNonNullProperty>()

    try {
      // language=JSON
      jsonAdapter.fromJson("{\"a\":null}")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().isEqualTo("Non-null value 'a' was null at \$.a")
    }
  }

  // moshi-IR exclusive!
  @Test
  fun multipleUnexpectedNullProperties() {
    val jsonAdapter = moshi.adapter<MultipleUnexpectedNulls>()

    try {
      // language=JSON
      jsonAdapter.fromJson("{\"a\":null,\"b\":null}")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected)
        .hasMessageThat()
        .isEqualTo(
          """
          Non-null value 'a' was null at $.a
          Non-null value 'b' was null at $.b
          """
            .trimIndent()
        )
    }
  }

  @JsonClass(generateAdapter = true) class MultipleUnexpectedNulls(val a: String, val b: String)

  @Test
  fun nonNullPropertySetToNullFromAdapterFailsWithJsonDataException() {
    val jsonAdapter =
      moshi
        .newBuilder()
        .add(
          object {
            @Suppress("UNUSED_PARAMETER") @FromJson fun fromJson(string: String): String? = null
          }
        )
        .build()
        .adapter<HasNonNullProperty>()

    try {
      // language=JSON
      jsonAdapter.fromJson("{\"a\":\"hello\"}")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().isEqualTo("Non-null value 'a' was null at \$.a")
    }
  }

  @JsonClass(generateAdapter = true)
  class HasNonNullProperty {
    var a: String = ""
  }

  @Test
  fun nonNullPropertyWithJsonNameSetToNullFailsWithJsonDataException() {
    val jsonAdapter = moshi.adapter<HasNonNullPropertyDifferentJsonName>()

    try {
      // language=JSON
      jsonAdapter.fromJson("{\"aPrime\":null}")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected)
        .hasMessageThat()
        .isEqualTo("Non-null value 'a' (JSON name 'aPrime') was null at \$.aPrime")
    }
  }

  @Test
  fun nonNullPropertyWithJsonNameSetToNullFromAdapterFailsWithJsonDataException() {
    val jsonAdapter =
      moshi
        .newBuilder()
        .add(
          object {
            @Suppress("UNUSED_PARAMETER") @FromJson fun fromJson(string: String): String? = null
          }
        )
        .build()
        .adapter<HasNonNullPropertyDifferentJsonName>()

    try {
      // language=JSON
      jsonAdapter.fromJson("{\"aPrime\":\"hello\"}")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected)
        .hasMessageThat()
        .isEqualTo("Non-null value 'a' (JSON name 'aPrime') was null at \$.aPrime")
    }
  }

  @JsonClass(generateAdapter = true)
  class HasNonNullPropertyDifferentJsonName {
    @Json(name = "aPrime") var a: String = ""
  }

  @Test
  fun nonNullConstructorParameterCalledWithNullFailsWithJsonDataException() {
    val jsonAdapter = moshi.adapter<HasNonNullConstructorParameter>()

    try {
      // language=JSON
      jsonAdapter.fromJson("{\"a\":null}")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().isEqualTo("Non-null value 'a' was null at \$.a")
    }
  }

  @Test
  fun nonNullConstructorParameterCalledWithNullFromAdapterFailsWithJsonDataException() {
    val jsonAdapter =
      moshi
        .newBuilder()
        .add(
          object {
            @Suppress("UNUSED_PARAMETER") @FromJson fun fromJson(string: String): String? = null
          }
        )
        .build()
        .adapter<HasNonNullConstructorParameter>()

    try {
      // language=JSON
      jsonAdapter.fromJson("{\"a\":\"hello\"}")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().isEqualTo("Non-null value 'a' was null at \$.a")
    }
  }

  @Retention(RUNTIME) annotation class Nullable

  @JsonClass(generateAdapter = true) data class HasNonNullConstructorParameter(val a: String)

  @JsonClass(generateAdapter = true) data class HasNullableConstructorParameter(val a: String?)

  @Test
  fun delegatesToInstalledAdaptersBeforeNullChecking() {
    assumeFalse(System.getProperty("moshi.r8Test", "false").toBoolean())
    val localMoshi =
      moshi
        .newBuilder()
        .add(
          object {
            @FromJson
            fun fromJson(@Nullable string: String?): String {
              return string ?: "fallback"
            }

            @ToJson
            fun toJson(@Nullable value: String?): String {
              return value ?: "fallback"
            }
          }
        )
        .build()

    val hasNonNullConstructorParameterAdapter = localMoshi.adapter<HasNonNullConstructorParameter>()
    assertThat(
        // language=JSON
        hasNonNullConstructorParameterAdapter.fromJson("{\"a\":null}")
      )
      .isEqualTo(HasNonNullConstructorParameter("fallback"))

    val hasNullableConstructorParameterAdapter =
      localMoshi.adapter<HasNullableConstructorParameter>()
    assertThat(
        // language=JSON
        hasNullableConstructorParameterAdapter.fromJson("{\"a\":null}")
      )
      .isEqualTo(HasNullableConstructorParameter("fallback"))
    // language=JSON
    assertThat(hasNullableConstructorParameterAdapter.toJson(HasNullableConstructorParameter(null)))
      .isEqualTo("{\"a\":\"fallback\"}")
  }

  @JsonClass(generateAdapter = true)
  data class HasNullableTypeWithGeneratedAdapter(val a: HasNonNullConstructorParameter?)

  @Test
  fun delegatesToInstalledAdaptersBeforeNullCheckingWithGeneratedAdapter() {
    val adapter = moshi.adapter<HasNullableTypeWithGeneratedAdapter>()

    val encoded = HasNullableTypeWithGeneratedAdapter(null)
    // language=JSON
    assertThat(adapter.toJson(encoded)).isEqualTo("""{}""")
    // language=JSON
    assertThat(adapter.serializeNulls().toJson(encoded)).isEqualTo("""{"a":null}""")

    // language=JSON
    val decoded = adapter.fromJson("""{"a":null}""")!!
    assertThat(decoded.a).isEqualTo(null)
  }

  @Test
  fun valueClass() {
    val adapter = moshi.adapter<ValueClass>()

    // Written as the bare underlying value, like kotlinx.serialization.
    assertThat(adapter.toJson(ValueClass(5))).isEqualTo("""5""")
    assertThat(adapter.fromJson("""6""")).isEqualTo(ValueClass(6))
    assertThat(adapter.fromJson("""null""")).isNull()
  }

  /**
   * A `null` underlying value is written as `null`, so a nullable property reads `null` and
   * `Label(null)` back as `null`.
   */
  @Test
  fun nullableUnderlyingValueClass() {
    val adapter = moshi.adapter<NullableTextLabelConsumer>()

    assertThat(adapter.toJson(NullableTextLabelConsumer(null))).isEqualTo("""{}""")
    assertThat(adapter.toJson(NullableTextLabelConsumer(NullableTextLabel(null))))
      .isEqualTo("""{}""")
    assertThat(adapter.serializeNulls().toJson(NullableTextLabelConsumer(NullableTextLabel(null))))
      .isEqualTo("""{"label":null}""")
    assertThat(adapter.toJson(NullableTextLabelConsumer(NullableTextLabel("hi"))))
      .isEqualTo("""{"label":"hi"}""")

    assertThat(adapter.fromJson("""{"label":null}""")).isEqualTo(NullableTextLabelConsumer(null))
    assertThat(adapter.fromJson("""{}""")).isEqualTo(NullableTextLabelConsumer(null))
    assertThat(adapter.fromJson("""{"label":"hi"}"""))
      .isEqualTo(NullableTextLabelConsumer(NullableTextLabel("hi")))
  }

  @JsonClass(generateAdapter = true)
  data class NonNullNullableUnderlyingConsumer(
    val label: NullableTextLabel,
    val wrapper: LabelWrapperValueClass,
    val generic: GenericInlineValueClass<String?>,
  )

  /**
   * A non-null property reads a JSON `null` as an instance with a `null` underlying value, like
   * kotlinx.serialization. `JsonWriter` leaves null values out by default, so it reads an absent
   * value the same way.
   */
  @Test
  fun nonNullPropertyWithNullUnderlyingValue() {
    val adapter = moshi.adapter<NonNullNullableUnderlyingConsumer>()

    val value =
      NonNullNullableUnderlyingConsumer(
        NullableTextLabel(null),
        LabelWrapperValueClass(NullableTextLabel(null)),
        GenericInlineValueClass(null),
      )
    assertThat(adapter.toJson(value)).isEqualTo("""{}""")
    assertThat(adapter.fromJson("""{}""")).isEqualTo(value)

    @Language("JSON") val json = """{"label":null,"wrapper":null,"generic":null}"""
    assertThat(adapter.serializeNulls().toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
  }

  /** A JSON `null` is an error if the underlying type of a non-null property is not nullable. */
  @Test
  fun nonNullPropertyWithNonNullUnderlyingValueSetToNull() {
    val adapter = moshi.adapter<InlineConsumer>()

    try {
      adapter.fromJson("""{"inline":null}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().contains("was null at \$.inline")
    }
  }

  /** The type argument of a generic inline value class can itself hold the `null`. */
  @Test
  fun nonNullPropertyWithNullUnderlyingValueInTypeArgument() {
    val adapter = moshi.adapter<GenericLabelConsumer>()

    val value = GenericLabelConsumer(GenericInlineValueClass(NullableTextLabel(null)))
    assertThat(adapter.toJson(value)).isEqualTo("""{}""")
    assertThat(adapter.fromJson("""{}""")).isEqualTo(value)
    assertThat(adapter.fromJson("""{"box":null}""")).isEqualTo(value)
  }

  @JsonClass(generateAdapter = true)
  data class GenericLabelConsumer(val box: GenericInlineValueClass<NullableTextLabel>)

  /** A `T?` underlying type holds `null` for every type argument, also a star projection. */
  @Test
  fun nonNullPropertyWithStarProjection() {
    val adapter = moshi.adapter<StarProjectedInlineConsumer>()

    assertThat(adapter.fromJson("""{"box":"a"}""")!!.box.value).isEqualTo("a")
    assertThat(adapter.fromJson("""{}""")!!.box.value).isNull()
    assertThat(adapter.fromJson("""{"box":null}""")!!.box.value).isNull()
  }

  /**
   * These properties have no instance with a `null` underlying value that the adapter can create,
   * so a `null` or absent value is an error. A `T & Any` underlying type can't hold `null`. A class
   * whose underlying property is ignored is written as an object. A qualified property has a custom
   * adapter.
   */
  @Test
  fun nonNullPropertiesThatCannotHoldNull() {
    val definitelyNonNullAdapter = moshi.adapter<DefinitelyNonNullInlineConsumer>()
    assertThat(definitelyNonNullAdapter.fromJson("""{"box":"a"}"""))
      .isEqualTo(DefinitelyNonNullInlineConsumer(DefinitelyNonNullInlineValueClass("a")))
    assertMissingOrNull(definitelyNonNullAdapter, "box")

    val ignoredAdapter = moshi.adapter<IgnoredNullablePropertyConsumer>()
    assertThat(ignoredAdapter.fromJson("""{"box":{}}"""))
      .isEqualTo(IgnoredNullablePropertyConsumer(IgnoredNullablePropertyValueClass()))
    assertMissingOrNull(ignoredAdapter, "box")

    val qualifiedAdapter =
      Moshi.Builder().add(PrefixedLabelAdapterFactory).build().adapter<QualifiedLabelConsumer>()
    assertThat(qualifiedAdapter.fromJson("""{"box":"label:a"}""")!!.box)
      .isEqualTo(NullableTextLabel("a"))
    assertMissingOrNull(qualifiedAdapter, "box")
  }

  @Retention(AnnotationRetention.RUNTIME) @JsonQualifier annotation class Prefixed

  /** Reads and writes a `@Prefixed` label as a string with a `label:` prefix. */
  object PrefixedLabelAdapterFactory : JsonAdapter.Factory {
    override fun create(type: Type, annotations: Set<Annotation>, moshi: Moshi): JsonAdapter<*>? {
      if (annotations.none { it is Prefixed }) {
        return null
      }
      return object : JsonAdapter<NullableTextLabel>() {
          override fun fromJson(reader: JsonReader) =
            NullableTextLabel(reader.nextString().removePrefix("label:"))

          override fun toJson(writer: JsonWriter, value: NullableTextLabel?) {
            writer.value("label:" + value!!.text)
          }
        }
        .nullSafe()
    }
  }

  private fun assertMissingOrNull(adapter: JsonAdapter<*>, name: String) {
    try {
      adapter.fromJson("""{}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().contains("Required value '$name' missing at \$")
    }
    try {
      adapter.fromJson("""{"$name":null}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().contains("was null at \$.$name")
    }
  }

  @JsonClass(generateAdapter = true)
  data class StarProjectedInlineConsumer(val box: NullableGenericInlineValueClass<*>)

  @JsonClass(generateAdapter = true)
  data class DefinitelyNonNullInlineConsumer(val box: DefinitelyNonNullInlineValueClass<String?>)

  @JsonClass(generateAdapter = true)
  data class IgnoredNullablePropertyConsumer(val box: IgnoredNullablePropertyValueClass)

  @JsonClass(generateAdapter = true)
  data class QualifiedLabelConsumer(@Prefixed val box: NullableTextLabel)

  @Test
  fun genericInlineValueClass() {
    val adapter = moshi.adapter<GenericInlineValueClass<String>>()

    @Language("JSON") val json = """"hi""""
    assertThat(adapter.toJson(GenericInlineValueClass("hi"))).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(GenericInlineValueClass("hi"))
  }

  @JsonClass(generateAdapter = true) data class InlineConsumer(val inline: ValueClass)

  @Test
  fun inlineClassConsumer() {
    val adapter = moshi.adapter<InlineConsumer>()

    val consumer = InlineConsumer(ValueClass(23))

    @Language("JSON") val expectedJson = """{"inline":23}"""
    assertThat(adapter.toJson(consumer)).isEqualTo(expectedJson)

    @Language("JSON") val testJson = """{"inline":42}"""
    val result = adapter.fromJson(testJson)!!
    assertThat(result.inline.i).isEqualTo(42)
  }

  @Test
  fun multiPropertyValueClass() {
    val adapter = moshi.adapter<MultiPropertyValueClass>()

    @Language("JSON") val json = """{"a":1,"b":"two"}"""
    assertThat(adapter.toJson(MultiPropertyValueClass(1, "two"))).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(MultiPropertyValueClass(1, "two"))

    try {
      adapter.fromJson("""{"a":1}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().isEqualTo("Required value 'b' missing at $")
    }
  }

  @Test
  fun multiPropertyValueClassWithDefaults() {
    val adapter = moshi.adapter<MultiPropertyValueClassWithDefaults>()

    @Language("JSON") val json = """{"a":1,"b":"two","c":3}"""
    assertThat(adapter.toJson(MultiPropertyValueClassWithDefaults(1, "two", 3))).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(MultiPropertyValueClassWithDefaults(1, "two", 3))

    // Only some defaults are used.
    assertThat(adapter.fromJson("""{"b":"two"}"""))
      .isEqualTo(MultiPropertyValueClassWithDefaults(b = "two"))
    assertThat(adapter.fromJson("""{"b":"two","c":5}"""))
      .isEqualTo(MultiPropertyValueClassWithDefaults(b = "two", c = 5))

    try {
      adapter.fromJson("""{"a":1}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().isEqualTo("Required value 'b' missing at $")
    }
  }

  @Test
  fun multiPropertyValueClassWithAllDefaults() {
    val adapter = moshi.adapter<MultiPropertyValueClassWithAllDefaults>()

    assertThat(adapter.fromJson("""{}""")).isEqualTo(MultiPropertyValueClassWithAllDefaults())
    assertThat(adapter.fromJson("""{"b":"two"}"""))
      .isEqualTo(MultiPropertyValueClassWithAllDefaults(b = "two"))
    assertThat(adapter.toJson(MultiPropertyValueClassWithAllDefaults()))
      .isEqualTo("""{"a":3,"b":"b"}""")
  }

  @Test
  fun multiPropertyValueClassWithNullableAndJsonName() {
    val adapter = moshi.adapter<MultiPropertyValueClassWithNullableAndJsonName>()

    @Language("JSON") val json = """{"renamed":1,"b":"two"}"""
    assertThat(adapter.toJson(MultiPropertyValueClassWithNullableAndJsonName(1, "two")))
      .isEqualTo(json)
    assertThat(adapter.fromJson(json))
      .isEqualTo(MultiPropertyValueClassWithNullableAndJsonName(1, "two"))

    assertThat(adapter.toJson(MultiPropertyValueClassWithNullableAndJsonName(1, null)))
      .isEqualTo("""{"renamed":1}""")
    assertThat(adapter.fromJson("""{"renamed":1,"b":null}"""))
      .isEqualTo(MultiPropertyValueClassWithNullableAndJsonName(1, null))
  }

  @JsonClass(generateAdapter = true)
  data class MultiPropertyValueClassConsumer(
    val value: MultiPropertyValueClass,
    val withDefaults: MultiPropertyValueClassWithDefaults =
      MultiPropertyValueClassWithDefaults(b = "x"),
  )

  @Test
  fun multiPropertyValueClassConsumer() {
    val adapter = moshi.adapter<MultiPropertyValueClassConsumer>()

    val consumer =
      MultiPropertyValueClassConsumer(
        MultiPropertyValueClass(1, "two"),
        MultiPropertyValueClassWithDefaults(4, "five", 6),
      )
    @Language("JSON")
    val json = """{"value":{"a":1,"b":"two"},"withDefaults":{"a":4,"b":"five","c":6}}"""
    assertThat(adapter.toJson(consumer)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(consumer)

    assertThat(adapter.fromJson("""{"value":{"a":1,"b":"two"}}"""))
      .isEqualTo(MultiPropertyValueClassConsumer(MultiPropertyValueClass(1, "two")))
  }

  @Test
  fun singlePropertyNonInlineValueClass() {
    val adapter = moshi.adapter<SinglePropertyValueClass>()

    assertThat(adapter.toJson(SinglePropertyValueClass(5))).isEqualTo("""{"i":5}""")
    assertThat(adapter.fromJson("""{"i":6}""")).isEqualTo(SinglePropertyValueClass(6))
    assertThat(adapter.fromJson("""{}""")).isEqualTo(SinglePropertyValueClass())
  }

  @Test
  fun valueClassWithDependentDefaults() {
    val adapter = moshi.adapter<ValueClassWithDependentDefaults>()

    assertThat(adapter.fromJson("""{"start":1}"""))
      .isEqualTo(ValueClassWithDependentDefaults(1, 2, "r1"))
    assertThat(adapter.fromJson("""{"start":1,"name":"x"}"""))
      .isEqualTo(ValueClassWithDependentDefaults(1, 2, "x"))
    assertThat(adapter.toJson(ValueClassWithDependentDefaults(1, 5, "x")))
      .isEqualTo("""{"start":1,"end":5,"name":"x"}""")
  }

  @Test
  fun valueClassWithTransientProperty() {
    val adapter = moshi.adapter<ValueClassWithTransient>()

    assertThat(adapter.toJson(ValueClassWithTransient(1, 2, 5)))
      .isEqualTo("""{"start":1,"end":5}""")
    assertThat(adapter.fromJson("""{"start":1}""")).isEqualTo(ValueClassWithTransient(1, 7, 8))
    // The transient property is ignored when it is present in the JSON.
    assertThat(adapter.fromJson("""{"start":1,"step":3}"""))
      .isEqualTo(ValueClassWithTransient(1, 7, 8))
  }

  @Test
  fun valueClassWithInlineValueClassProperty() {
    val adapter = moshi.adapter<ValueClassWithInlineProperty>()

    @Language("JSON") val json = """{"x":1,"inline":2}"""
    assertThat(adapter.toJson(ValueClassWithInlineProperty(1, ValueClass(2)))).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(ValueClassWithInlineProperty(1, ValueClass(2)))
    assertThat(adapter.fromJson("""{"x":2}""")).isEqualTo(ValueClassWithInlineProperty(2))
  }

  @Test
  fun valueClassWithNonNullInlineValueClassDefault() {
    val adapter = moshi.adapter<ValueClassWithNonNullInlineDefault>()

    @Language("JSON") val json = """{"x":1,"inline":2}"""
    assertThat(adapter.toJson(ValueClassWithNonNullInlineDefault(1, ValueClass(2)))).isEqualTo(json)
    assertThat(adapter.fromJson(json))
      .isEqualTo(ValueClassWithNonNullInlineDefault(1, ValueClass(2)))
    assertThat(adapter.fromJson("""{"x":2}""")).isEqualTo(ValueClassWithNonNullInlineDefault(2))
  }

  @Test
  fun inlineModifierValueClass() {
    val adapter = moshi.adapter<InlineModifierValueClass>()

    assertThat(adapter.toJson(InlineModifierValueClass(5))).isEqualTo("""{"i":5}""")
    assertThat(adapter.fromJson("""{"i":6}""")).isEqualTo(InlineModifierValueClass(6))
    assertThat(adapter.fromJson("""{}""")).isEqualTo(InlineModifierValueClass(0))
  }

  @JsonClass(generateAdapter = true)
  data class InlineModifierConsumer(
    val required: InlineModifierValueClass,
    val nonNull: InlineModifierValueClass = InlineModifierValueClass(1),
    val nullable: InlineModifierValueClass? = null,
  )

  @Test
  fun inlineModifierValueClassConsumer() {
    val adapter = moshi.adapter<InlineModifierConsumer>()

    @Language("JSON") val json = """{"required":{"i":1},"nonNull":{"i":2},"nullable":{"i":3}}"""
    val value =
      InlineModifierConsumer(
        InlineModifierValueClass(1),
        InlineModifierValueClass(2),
        InlineModifierValueClass(3),
      )
    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
    assertThat(adapter.fromJson("""{"required":{"i":4}}"""))
      .isEqualTo(InlineModifierConsumer(InlineModifierValueClass(4)))
  }

  @JsonClass(generateAdapter = true)
  data class DataClassWithInlineDefaults(
    val x: Int,
    val nullable: ValueClass? = null,
    val nonNull: ValueClass = ValueClass(1),
  )

  @Test
  fun dataClassWithInlineValueClassDefaults() {
    val adapter = moshi.adapter<DataClassWithInlineDefaults>()

    @Language("JSON") val json = """{"x":1,"nullable":2,"nonNull":3}"""
    val value = DataClassWithInlineDefaults(1, ValueClass(2), ValueClass(3))
    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
    assertThat(adapter.fromJson("""{"x":2}""")).isEqualTo(DataClassWithInlineDefaults(2))
  }

  @JsonClass(generateAdapter = true)
  data class PrimitiveInlineDefaults(
    val x: Int,
    val nested: NestedInlineValueClass = NestedInlineValueClass(ValueClass(1)),
    val nullableNested: NestedInlineValueClass? = null,
    val unsigned: UInt = 3u,
    val duration: Duration = 5.milliseconds,
  )

  /**
   * The JVM passes these inline value classes as primitives. That includes ones that wrap another
   * inline value class, and standard library ones whose underlying property is private.
   */
  @Test
  fun inlineValueClassDefaultsWithPrimitiveUnderlyingTypes() {
    val moshi =
      Moshi.Builder()
        .add(UInt::class.java, UIntAdapter())
        .add(Duration::class.java, DurationAdapter())
        .build()
    val adapter = moshi.adapter<PrimitiveInlineDefaults>()

    @Language("JSON")
    val json = """{"x":1,"nested":2,"nullableNested":3,"unsigned":4,"duration":6}"""
    val value =
      PrimitiveInlineDefaults(
        1,
        NestedInlineValueClass(ValueClass(2)),
        NestedInlineValueClass(ValueClass(3)),
        4u,
        6.milliseconds,
      )
    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
    assertThat(adapter.fromJson("""{"x":2}""")).isEqualTo(PrimitiveInlineDefaults(2))
  }

  @JsonClass(generateAdapter = true)
  data class ReferenceInlineDefaults(
    val x: Int,
    val text: TextValueClass = TextValueClass("a"),
    val nullableText: TextValueClass? = TextValueClass("b"),
  )

  @Test
  fun inlineValueClassDefaultsWithReferenceUnderlyingTypes() {
    val adapter = moshi.adapter<ReferenceInlineDefaults>()

    @Language("JSON") val json = """{"x":1,"text":"c","nullableText":"d"}"""
    val value = ReferenceInlineDefaults(1, TextValueClass("c"), TextValueClass("d"))
    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
    assertThat(adapter.fromJson("""{"x":2}""")).isEqualTo(ReferenceInlineDefaults(2))
    assertThat(adapter.fromJson("""{"x":2,"nullableText":null}"""))
      .isEqualTo(ReferenceInlineDefaults(2, nullableText = null))
  }

  @JsonClass(generateAdapter = true)
  data class NullableUnderlyingInlineDefaults(
    val x: Int,
    val label: NullableTextLabel = NullableTextLabel("a"),
    val nullableLabel: NullableTextLabel? = NullableTextLabel("b"),
    val inner: NullableInnerValueClass = NullableInnerValueClass(ValueClass(1)),
    val int: NullableIntValueClass = NullableIntValueClass(2),
  )

  /**
   * An inline value class whose underlying type is nullable is unboxed in the primary constructor
   * and boxed in the synthetic defaults constructor.
   */
  @Test
  fun inlineValueClassDefaultsWithNullableUnderlyingTypes() {
    val adapter = moshi.adapter<NullableUnderlyingInlineDefaults>()

    assertThat(adapter.fromJson("""{"x":1}""")).isEqualTo(NullableUnderlyingInlineDefaults(1))
    // A JSON null for a non-null property is an instance with a null underlying value.
    assertThat(adapter.fromJson("""{"x":1,"label":null,"inner":null,"int":null}"""))
      .isEqualTo(
        NullableUnderlyingInlineDefaults(
          1,
          label = NullableTextLabel(null),
          inner = NullableInnerValueClass(null),
          int = NullableIntValueClass(null),
        )
      )
    assertThat(adapter.fromJson("""{"x":1,"nullableLabel":null}"""))
      .isEqualTo(NullableUnderlyingInlineDefaults(1, nullableLabel = null))

    @Language("JSON") val json = """{"x":1,"label":"c","nullableLabel":"d","inner":3,"int":4}"""
    val value =
      NullableUnderlyingInlineDefaults(
        1,
        NullableTextLabel("c"),
        NullableTextLabel("d"),
        NullableInnerValueClass(ValueClass(3)),
        NullableIntValueClass(4),
      )
    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
  }

  @JsonClass(generateAdapter = true)
  data class GenericInlineDefaults(
    val x: Int,
    val text: GenericInlineValueClass<String> = GenericInlineValueClass("a"),
    val int: GenericInlineValueClass<Int> = GenericInlineValueClass(1),
    val nullable: GenericInlineValueClass<String>? = null,
    val nonNullBound: NonNullGenericInlineValueClass<String> = NonNullGenericInlineValueClass("d"),
    val list: ListInlineValueClass<String> = ListInlineValueClass(listOf("f")),
  )

  @Test
  fun genericInlineValueClassDefaults() {
    val adapter = moshi.adapter<GenericInlineDefaults>()

    @Language("JSON")
    val json = """{"x":1,"text":"b","int":2,"nullable":"c","nonNullBound":"e","list":["g"]}"""
    val value =
      GenericInlineDefaults(
        1,
        GenericInlineValueClass("b"),
        GenericInlineValueClass(2),
        GenericInlineValueClass("c"),
        NonNullGenericInlineValueClass("e"),
        ListInlineValueClass(listOf("g")),
      )
    assertThat(adapter.toJson(value)).isEqualTo(json)
    val read = adapter.fromJson(json)!!
    assertThat(read).isEqualTo(value)
    // Fails if the adapter read the type argument as a Double. The value is compared as `Any`,
    // because Kotlin converts any `Number` when it reads one as an `Int`.
    assertThat(read.int.value as Any).isEqualTo(2)
    assertThat(adapter.fromJson("""{"x":2}""")).isEqualTo(GenericInlineDefaults(2))
  }

  @JsonClass(generateAdapter = true)
  data class TransientInlineParameters(
    val x: Int,
    @Transient val inline: ValueClass = ValueClass(1),
    @Transient val nested: NestedInlineValueClass = NestedInlineValueClass(ValueClass(2)),
    @Transient val text: TextValueClass = TextValueClass("a"),
    @Transient val label: NullableTextLabel = NullableTextLabel("b"),
    @Transient val generic: GenericInlineValueClass<String> = GenericInlineValueClass("c"),
    @Transient val unsigned: UInt = 3u,
    val present: NestedInlineValueClass = NestedInlineValueClass(ValueClass(4)),
  )

  @Test
  fun transientInlineValueClassParameters() {
    val adapter = moshi.adapter<TransientInlineParameters>()

    assertThat(adapter.fromJson("""{"x":1}""")).isEqualTo(TransientInlineParameters(1))
    assertThat(adapter.fromJson("""{"x":1,"present":5}"""))
      .isEqualTo(TransientInlineParameters(1, present = NestedInlineValueClass(ValueClass(5))))
    assertThat(adapter.toJson(TransientInlineParameters(1))).isEqualTo("""{"x":1,"present":4}""")
  }

  /** A transient parameter makes the adapter call the defaults constructor for every value. */
  @JsonClass(generateAdapter = true)
  data class RequiredInlineParameters(
    val nested: NestedInlineValueClass,
    val generic: GenericInlineValueClass<String>,
    val label: NullableTextLabel,
    val text: TextValueClass,
    @Transient val skipped: Int = 4,
  )

  @Test
  fun requiredInlineValueClassParametersWithTransientParameter() {
    val adapter = moshi.adapter<RequiredInlineParameters>()

    val value =
      RequiredInlineParameters(
        NestedInlineValueClass(ValueClass(5)),
        GenericInlineValueClass("a"),
        NullableTextLabel(null),
        TextValueClass("b"),
      )
    // The label has a null underlying value, so it is left out.
    @Language("JSON") val json = """{"nested":5,"generic":"a","text":"b"}"""
    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
    assertThat(adapter.fromJson("""{"nested":5,"generic":"a","label":null,"text":"b"}"""))
      .isEqualTo(value)
  }

  @Test
  fun inlineValueClassThatWrapsNullableUnderlyingInlineClass() {
    val adapter = moshi.adapter<LabelWrapperValueClass>()

    val value = LabelWrapperValueClass(NullableTextLabel("b"))
    assertThat(adapter.toJson(value)).isEqualTo(""""b"""")
    assertThat(adapter.fromJson(""""b"""")).isEqualTo(value)
  }

  /** With no value to write, a class whose only property is ignored keeps the object form. */
  @Test
  fun inlineValueClassWithIgnoredProperty() {
    val adapter = moshi.adapter<IgnoredPropertyValueClass>()

    assertThat(adapter.toJson(IgnoredPropertyValueClass(3))).isEqualTo("""{}""")
    assertThat(adapter.fromJson("""{}""")).isEqualTo(IgnoredPropertyValueClass(7))
    assertThat(adapter.fromJson("""{"i":3}""")).isEqualTo(IgnoredPropertyValueClass(7))
  }

  class UIntAdapter : JsonAdapter<UInt>() {
    override fun fromJson(reader: JsonReader): UInt = reader.nextInt().toUInt()

    override fun toJson(writer: JsonWriter, value: UInt?) {
      writer.value(value!!.toLong())
    }
  }

  class DurationAdapter : JsonAdapter<Duration>() {
    override fun fromJson(reader: JsonReader): Duration = reader.nextLong().milliseconds

    override fun toJson(writer: JsonWriter, value: Duration?) {
      writer.value(value!!.inWholeMilliseconds)
    }
  }

  // Regression test for https://github.com/square/moshi/issues/955
  @Test
  fun backwardReferencingTypeVars() {
    val adapter = moshi.adapter<TextAssetMetaData>()

    @Language("JSON") val testJson = """{"text":"text"}"""

    assertThat(adapter.toJson(TextAssetMetaData("text"))).isEqualTo(testJson)

    val result = adapter.fromJson(testJson)!!
    assertThat(result.text).isEqualTo("text")
  }

  @JsonClass(generateAdapter = true)
  class TextAssetMetaData(val text: String) : AssetMetaData<TextAsset>()

  class TextAsset : Asset<TextAsset>()

  abstract class Asset<A : Asset<A>>

  abstract class AssetMetaData<A : Asset<A>>

  // Regression test for https://github.com/ZacSweers/MoshiX/issues/125
  @Test
  fun selfReferencingTypeVars() {
    val adapter = moshi.adapter<StringNodeNumberNode>()

    val data =
      StringNodeNumberNode().also {
        it.t = StringNodeNumberNode().also { it.text = "child 1" }
        it.text = "root"
        it.r =
          NumberStringNode().also {
            it.number = 0
            it.t = NumberStringNode().also { it.number = 1 }
            it.r = StringNodeNumberNode().also { it.text = "grand child 1" }
          }
      }

    assertThat(adapter.toJson(data))
      // language=JSON
      .isEqualTo(
        """
        {"text":"root","r":{"number":0,"r":{"text":"grand child 1"},"t":{"number":1}},"t":{"text":"child 1"}}
        """
          .trimIndent()
      )
  }

  @JsonClass(generateAdapter = true)
  open class Node<T : Node<T, R>, R : Node<R, T>> {
    // kotlin-reflect doesn't preserve ordering, so put these in alphabetical order so that
    // both reflective and code gen tests work the same
    var r: R? = null
    var t: T? = null
  }

  @JsonClass(generateAdapter = true)
  class StringNodeNumberNode : Node<StringNodeNumberNode, NumberStringNode>() {
    var text: String = ""
  }

  @JsonClass(generateAdapter = true)
  class NumberStringNode : Node<NumberStringNode, StringNodeNumberNode>() {
    var number: Int = 0
  }

  // Regression test for https://github.com/square/moshi/issues/968
  @Test
  fun abstractSuperProperties() {
    val adapter = moshi.adapter<InternalAbstractProperty>()

    @Language("JSON") val testJson = """{"test":"text"}"""

    assertThat(adapter.toJson(InternalAbstractProperty("text"))).isEqualTo(testJson)

    val result = adapter.fromJson(testJson)!!
    assertThat(result.test).isEqualTo("text")
  }

  abstract class InternalAbstractPropertyBase {
    internal abstract val test: String

    // Regression for https://github.com/square/moshi/issues/974
    abstract fun abstractFun(): String
  }

  @JsonClass(generateAdapter = true)
  class InternalAbstractProperty(override val test: String) : InternalAbstractPropertyBase() {
    override fun abstractFun(): String {
      return test
    }
  }

  // Regression test for https://github.com/square/moshi/issues/975
  @Test
  fun multipleConstructors() {
    val adapter = moshi.adapter<MultipleConstructorsB>()

    // language=JSON
    assertThat(adapter.toJson(MultipleConstructorsB(6))).isEqualTo("""{"f":{"f":6},"b":6}""")

    @Language("JSON") val testJson = """{"b":6}"""
    val result = adapter.fromJson(testJson)!!
    assertThat(result.b).isEqualTo(6)
  }

  @JsonClass(generateAdapter = true) class MultipleConstructorsA(val f: Int)

  @JsonClass(generateAdapter = true)
  class MultipleConstructorsB(val f: MultipleConstructorsA = MultipleConstructorsA(5), val b: Int) {
    constructor(f: Int, b: Int = 6) : this(MultipleConstructorsA(f), b)
  }

  @Test
  fun `multiple non-property parameters`() {
    val adapter = moshi.adapter<MultipleNonPropertyParameters>()

    @Language("JSON") val testJson = """{"prop":7}"""

    assertThat(adapter.toJson(MultipleNonPropertyParameters(7))).isEqualTo(testJson)

    val result = adapter.fromJson(testJson)!!
    assertThat(result.prop).isEqualTo(7)
  }

  @JsonClass(generateAdapter = true)
  class MultipleNonPropertyParameters(val prop: Int, param1: Int = 1, param2: Int = 2) {
    init {
      // Ensure the params always uses their default value
      require(param1 == 1)
      require(param2 == 2)
    }
  }

  // Tests the case of multiple parameters with no parameter properties.
  @Test
  fun `only multiple non-property parameters`() {
    val adapter = moshi.adapter<OnlyMultipleNonPropertyParameters>()

    @Language("JSON") val testJson = """{"prop":7}"""

    assertThat(adapter.toJson(OnlyMultipleNonPropertyParameters().apply { prop = 7 }))
      .isEqualTo(testJson)

    val result = adapter.fromJson(testJson)!!
    assertThat(result.prop).isEqualTo(7)
  }

  @JsonClass(generateAdapter = true)
  class OnlyMultipleNonPropertyParameters(param1: Int = 1, param2: Int = 2) {
    init {
      // Ensure the params always uses their default value
      require(param1 == 1)
      require(param2 == 2)
    }

    var prop: Int = 0
  }

  @Test
  fun typeAliasUnwrapping() {
    val adapter =
      moshi
        .newBuilder()
        .add(Types.supertypeOf(Int::class.javaObjectType), moshi.adapter<Int>())
        .build()
        .adapter<TypeAliasUnwrapping>()

    @Language("JSON")
    val testJson =
      """{"simpleClass":6,"parameterized":{"value":6},"wildcardIn":{"value":6},"wildcardOut":{"value":6},"complex":{"value":[{"value":6}]}}"""

    val testValue =
      TypeAliasUnwrapping(
        simpleClass = 6,
        parameterized = GenericClass(6),
        wildcardIn = GenericClass(6),
        wildcardOut = GenericClass(6),
        complex = GenericClass(listOf(GenericClass(6))),
      )
    assertThat(adapter.toJson(testValue)).isEqualTo(testJson)

    val result = adapter.fromJson(testJson)!!
    assertThat(result).isEqualTo(testValue)
  }

  @JsonClass(generateAdapter = true)
  data class TypeAliasUnwrapping(
    val simpleClass: TypeAlias,
    val parameterized: GenericClass<TypeAlias>,
    val wildcardIn: GenericClass<in TypeAlias>,
    val wildcardOut: GenericClass<out TypeAlias>,
    val complex: GenericClass<GenericTypeAlias>?,
  )

  // Regression test for https://github.com/square/moshi/issues/991
  @Test
  fun nullablePrimitiveProperties() {
    val adapter = moshi.adapter<NullablePrimitives>()

    @Language("JSON")
    val testJson =
      """{"objectType":"value","boolean":true,"byte":3,"char":"a","short":3,"int":3,"long":3,"float":3.2,"double":3.2}"""

    val instance =
      NullablePrimitives(
        objectType = "value",
        boolean = true,
        byte = 3,
        char = 'a',
        short = 3,
        int = 3,
        long = 3,
        float = 3.2f,
        double = 3.2,
      )
    assertThat(adapter.toJson(instance)).isEqualTo(testJson)

    val result = adapter.fromJson(testJson)!!
    assertThat(result).isEqualTo(instance)
  }

  @JsonClass(generateAdapter = true)
  data class NullablePrimitives(
    val objectType: String = "",
    val boolean: Boolean,
    val nullableBoolean: Boolean? = null,
    val byte: Byte,
    val nullableByte: Byte? = null,
    val char: Char,
    val nullableChar: Char? = null,
    val short: Short,
    val nullableShort: Short? = null,
    val int: Int,
    val nullableInt: Int? = null,
    val long: Long,
    val nullableLong: Long? = null,
    val float: Float,
    val nullableFloat: Float? = null,
    val double: Double,
    val nullableDouble: Double? = null,
  )

  // Regression test for https://github.com/square/moshi/issues/990
  @Test
  fun nullableProperties() {
    val adapter = moshi.adapter<NullableList>()

    @Language("JSON") val testJson = """{"nullableList":null}"""

    assertThat(adapter.serializeNulls().toJson(NullableList(null))).isEqualTo(testJson)

    val result = adapter.fromJson(testJson)!!
    assertThat(result.nullableList).isNull()
  }

  @JsonClass(generateAdapter = true) data class NullableList(val nullableList: List<Any>?)

  @Test
  fun typeAliasNullability() {
    val adapter = moshi.adapter<TypeAliasNullability>()

    @Language("JSON")
    val testJson =
      """{"aShouldBeNonNull":3,"nullableAShouldBeNullable":null,"redundantNullableAShouldBeNullable":null,"manuallyNullableAShouldBeNullable":null,"convolutedMultiNullableShouldBeNullable":null,"deepNestedNullableShouldBeNullable":null}"""

    val instance = TypeAliasNullability(3, null, null, null, null, null)
    assertThat(adapter.serializeNulls().toJson(instance)).isEqualTo(testJson)

    val result = adapter.fromJson(testJson)!!
    assertThat(result).isEqualTo(instance)
  }

  @Suppress("REDUNDANT_NULLABLE")
  @JsonClass(generateAdapter = true)
  data class TypeAliasNullability(
    val aShouldBeNonNull: A,
    val nullableAShouldBeNullable: NullableA,
    val redundantNullableAShouldBeNullable: NullableA?,
    val manuallyNullableAShouldBeNullable: A?,
    val convolutedMultiNullableShouldBeNullable: NullableB?,
    val deepNestedNullableShouldBeNullable: E,
  )

  // Regression test for https://github.com/square/moshi/issues/1009
  @Test
  fun outDeclaration() {
    val adapter = moshi.adapter<OutDeclaration<Int>>()

    @Language("JSON") val testJson = """{"input":3}"""

    val instance = OutDeclaration(3)
    assertThat(adapter.serializeNulls().toJson(instance)).isEqualTo(testJson)

    val result = adapter.fromJson(testJson)!!
    assertThat(result).isEqualTo(instance)
  }

  @JsonClass(generateAdapter = true) data class OutDeclaration<out T>(val input: T)

  @Test
  fun intersectionTypes() {
    val adapter = moshi.adapter<IntersectionTypes<IntersectionTypesEnum>>()

    @Language("JSON") val testJson = """{"value":"VALUE"}"""

    val instance = IntersectionTypes(IntersectionTypesEnum.VALUE)
    assertThat(adapter.serializeNulls().toJson(instance)).isEqualTo(testJson)

    val result = adapter.fromJson(testJson)!!
    assertThat(result).isEqualTo(instance)
  }

  interface IntersectionTypeInterface<E : Enum<E>>

  @JsonClass(generateAdapter = false)
  enum class IntersectionTypesEnum : IntersectionTypeInterface<IntersectionTypesEnum> {
    VALUE
  }

  @JsonClass(generateAdapter = true)
  data class IntersectionTypes<E>(val value: E) where E : Enum<E>, E : IntersectionTypeInterface<E>

  @Test
  fun transientConstructorParameter() {
    val jsonAdapter = moshi.adapter<TransientConstructorParameter>()

    val encoded = TransientConstructorParameter(3, 5)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"b":6}""")!!
    assertThat(decoded.a).isEqualTo(-1)
    assertThat(decoded.b).isEqualTo(6)
  }

  @JsonClass(generateAdapter = true)
  class TransientConstructorParameter(@Transient var a: Int = -1, var b: Int = -1)

  @Test
  fun multipleTransientConstructorParameters() {
    val jsonAdapter = moshi.adapter(MultipleTransientConstructorParameters::class.java)

    val encoded = MultipleTransientConstructorParameters(3, 5, 7)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"b":6}""")!!
    assertThat(decoded.a).isEqualTo(-1)
    assertThat(decoded.b).isEqualTo(6)
    assertThat(decoded.c).isEqualTo(-1)
  }

  @JsonClass(generateAdapter = true)
  class MultipleTransientConstructorParameters(
    @Transient var a: Int = -1,
    var b: Int = -1,
    @Transient var c: Int = -1,
  )

  @Test
  fun transientProperty() {
    val jsonAdapter = moshi.adapter<TransientProperty>()

    val encoded = TransientProperty()
    encoded.a = 3
    encoded.setB(4)
    encoded.c = 5
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"c":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"b":5,"c":6}""")!!
    assertThat(decoded.a).isEqualTo(-1)
    assertThat(decoded.getB()).isEqualTo(-1)
    assertThat(decoded.c).isEqualTo(6)
  }

  @JsonClass(generateAdapter = true)
  class TransientProperty {
    @Transient var a: Int = -1
    @Transient private var b: Int = -1
    var c: Int = -1

    fun getB() = b

    fun setB(b: Int) {
      this.b = b
    }
  }

  @Test
  fun ignoredConstructorParameter() {
    val jsonAdapter = moshi.adapter<IgnoredConstructorParameter>()

    val encoded = IgnoredConstructorParameter(3, 5)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"b":6}""")!!
    assertThat(decoded.a).isEqualTo(-1)
    assertThat(decoded.b).isEqualTo(6)
  }

  @JsonClass(generateAdapter = true)
  class IgnoredConstructorParameter(@Json(ignore = true) var a: Int = -1, var b: Int = -1)

  @Test
  fun multipleIgnoredConstructorParameters() {
    val jsonAdapter = moshi.adapter(MultipleIgnoredConstructorParameters::class.java)

    val encoded = MultipleIgnoredConstructorParameters(3, 5, 7)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"b":6}""")!!
    assertThat(decoded.a).isEqualTo(-1)
    assertThat(decoded.b).isEqualTo(6)
    assertThat(decoded.c).isEqualTo(-1)
  }

  @JsonClass(generateAdapter = true)
  class MultipleIgnoredConstructorParameters(
    @Json(ignore = true) var a: Int = -1,
    var b: Int = -1,
    @Json(ignore = true) var c: Int = -1,
  )

  @Test
  fun ignoredProperty() {
    val jsonAdapter = moshi.adapter<IgnoredProperty>()

    val encoded = IgnoredProperty()
    encoded.a = 3
    encoded.setB(4)
    encoded.c = 5
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"c":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"b":5,"c":6}""")!!
    assertThat(decoded.a).isEqualTo(-1)
    assertThat(decoded.getB()).isEqualTo(-1)
    assertThat(decoded.c).isEqualTo(6)
  }

  @JsonClass(generateAdapter = true)
  class IgnoredProperty {
    @Json(ignore = true) var a: Int = -1
    @Json(ignore = true) private var b: Int = -1
    var c: Int = -1

    fun getB() = b

    fun setB(b: Int) {
      this.b = b
    }
  }

  @Test
  fun propertyNameHasDollarSign() {
    val jsonAdapter = moshi.adapter<PropertyWithDollarSign>()

    val value = PropertyWithDollarSign("apple", "banana")
    val json = """{"${'$'}a":"apple","${'$'}b":"banana"}"""
    assertThat(jsonAdapter.toJson(value)).isEqualTo(json)
    assertThat(jsonAdapter.fromJson(json)).isEqualTo(value)
  }

  @JsonClass(generateAdapter = true)
  data class PropertyWithDollarSign(val `$a`: String, @Json(name = "\$b") val b: String)

  // Regression test for https://github.com/ZacSweers/MoshiX/issues/878
  @Test
  fun typealiasToNestedGenericClass() {
    val adapter = moshi.adapter<TypealiasNestedGenericData>()
    @Language("JSON") val json = """{"subtitle":{"text":{"value":"hello"}}}"""
    val result = adapter.fromJson(json)!!
    assertThat(result.subtitle)
      .isEqualTo(TypealiasGenericListItem.Subtitle(TypealiasMyText("hello")))
    assertThat(adapter.toJson(result)).isEqualTo(json)
  }
}

typealias TypeAlias = Int

@Suppress("REDUNDANT_PROJECTION")
typealias GenericTypeAlias = List<out GenericClass<in TypeAlias>?>?

@JsonClass(generateAdapter = true) data class GenericClass<T>(val value: T)

// Has to be outside since value classes are only allowed on top level
// Value cannot be absent for now
@JvmInline @JsonClass(generateAdapter = true) value class ValueClass(val i: Int = 0)

// Value classes with multiple properties (Kotlin 2.5+, -Xfull-value-classes). On the JVM these
// compile to regular classes with no constructor-impl/box-impl functions.
@JsonClass(generateAdapter = true) value class MultiPropertyValueClass(val a: Int, val b: String)

@JsonClass(generateAdapter = true)
value class MultiPropertyValueClassWithDefaults(val a: Int = 3, val b: String, val c: Int = 4)

@JsonClass(generateAdapter = true)
value class MultiPropertyValueClassWithAllDefaults(val a: Int = 3, val b: String = "b")

@JsonClass(generateAdapter = true)
value class MultiPropertyValueClassWithNullableAndJsonName(
  @Json(name = "renamed") val a: Int,
  val b: String?,
)

// A single-property value class without @JvmInline also compiles to a regular class.
@JsonClass(generateAdapter = true) value class SinglePropertyValueClass(val i: Int = 0)

// Defaults that read earlier constructor parameters.
@JsonClass(generateAdapter = true)
value class ValueClassWithDependentDefaults(
  val start: Int,
  val end: Int = start + 1,
  val name: String = "r$start",
)

// A transient property whose default is read by a later default.
@JsonClass(generateAdapter = true)
value class ValueClassWithTransient(
  val start: Int,
  @Transient val step: Int = 7,
  val end: Int = start + step,
)

// A full value class that holds an inline value class.
@JsonClass(generateAdapter = true)
value class ValueClassWithInlineProperty(val x: Int, val inline: ValueClass? = null)

// A full value class that holds a non-null inline value class with a default.
@JsonClass(generateAdapter = true)
value class ValueClassWithNonNullInlineDefault(val x: Int, val inline: ValueClass = ValueClass(1))

@JvmInline
@JsonClass(generateAdapter = true)
value class NullableTextLabel(val text: String? = null)

@JsonClass(generateAdapter = true)
data class NullableTextLabelConsumer(val label: NullableTextLabel?)

@JvmInline @JsonClass(generateAdapter = true) value class GenericInlineValueClass<T>(val value: T)

@JvmInline
@JsonClass(generateAdapter = true)
value class NestedInlineValueClass(val inner: ValueClass)

@JvmInline
@JsonClass(generateAdapter = true)
value class NonNullGenericInlineValueClass<T : Any>(val value: T)

@JvmInline
@JsonClass(generateAdapter = true)
value class ListInlineValueClass<T>(val items: List<T>)

@JvmInline
@JsonClass(generateAdapter = true)
value class LabelWrapperValueClass(val label: NullableTextLabel = NullableTextLabel("a"))

@JvmInline @JsonClass(generateAdapter = true) value class TextValueClass(val text: String)

@JvmInline
@JsonClass(generateAdapter = true)
value class NullableInnerValueClass(val inner: ValueClass?)

@JvmInline @JsonClass(generateAdapter = true) value class NullableIntValueClass(val i: Int?)

@JvmInline
@JsonClass(generateAdapter = true)
value class IgnoredPropertyValueClass(@Json(ignore = true) val i: Int = 7)

@JvmInline
@JsonClass(generateAdapter = true)
value class IgnoredNullablePropertyValueClass(@Json(ignore = true) val text: String? = "default")

@JvmInline
@JsonClass(generateAdapter = true)
value class NullableGenericInlineValueClass<T>(val value: T?)

@JvmInline
@JsonClass(generateAdapter = true)
value class DefinitelyNonNullInlineValueClass<T>(val value: T & Any)

// An inline value class declared with the `inline` modifier instead of `@JvmInline`. Kotlin 2.5.0
// ignores `inline` when full value classes are enabled, so this only compiles to an inline value
// class on Kotlin 2.5.20 or later.
@JsonClass(generateAdapter = true) inline value class InlineModifierValueClass(val i: Int = 0)

typealias A = Int

typealias NullableA = A?

typealias B = NullableA

@Suppress("REDUNDANT_NULLABLE")
typealias NullableB = B?

typealias C = NullableA

typealias D = C

typealias E = D

// Regression test for https://github.com/ZacSweers/MoshiX/issues/878
@JsonClass(generateAdapter = true)
data class TypealiasGenericListItem<TextT>(
  @Json(name = "subtitle") val subtitle: Subtitle<TextT>?
) {
  @JsonClass(generateAdapter = true)
  data class Subtitle<TextT>(@Json(name = "text") val text: TextT?)
}

@JsonClass(generateAdapter = true)
data class TypealiasMyText(@Json(name = "value") val value: String)

typealias TypealiasMySubtitle = TypealiasGenericListItem.Subtitle<TypealiasMyText>

@JsonClass(generateAdapter = true)
data class TypealiasNestedGenericData(@Json(name = "subtitle") val subtitle: TypealiasMySubtitle?)
