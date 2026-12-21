// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.ir.objectform

import com.google.common.truth.Truth.assertThat
import com.squareup.moshi.Json
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import com.squareup.moshi.adapter
import dev.zacsweers.moshix.sealed.annotations.TypeLabel
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import org.intellij.lang.annotations.Language
import org.junit.Test

/**
 * Tests for the `inlineValueClasses` option set to false. This project turns it off, so the
 * adapters that moshi-ir generates here read and write inline value classes as JSON objects, like
 * MoshiX 0.39.1 and earlier.
 */
class InlineValueClassObjectFormTest {

  private val moshi = Moshi.Builder().build()

  @Test
  fun valueClass() {
    val adapter = moshi.adapter<ValueClass>()

    val inline = ValueClass(5)

    val expectedJson = """{"i":5}"""
    assertThat(adapter.toJson(inline)).isEqualTo(expectedJson)

    val testJson = """{"i":6}"""
    val result = adapter.fromJson(testJson)!!
    assertThat(result.i).isEqualTo(6)

    val testEmptyJson = """{}"""
    val result2 = adapter.fromJson(testEmptyJson)!!
    assertThat(result2.i).isEqualTo(0)
  }

  /** `null` and `Label(null)` are different values and have different JSON. */
  @Test
  fun nullableUnderlyingValueClass() {
    val adapter = moshi.adapter<NullableTextLabelConsumer>()

    assertThat(adapter.toJson(NullableTextLabelConsumer(null))).isEqualTo("""{}""")
    assertThat(adapter.toJson(NullableTextLabelConsumer(NullableTextLabel(null))))
      .isEqualTo("""{"label":{}}""")
    assertThat(adapter.toJson(NullableTextLabelConsumer(NullableTextLabel("hi"))))
      .isEqualTo("""{"label":{"text":"hi"}}""")

    assertThat(adapter.fromJson("""{"label":null}""")).isEqualTo(NullableTextLabelConsumer(null))
    assertThat(adapter.fromJson("""{"label":{}}"""))
      .isEqualTo(NullableTextLabelConsumer(NullableTextLabel(null)))
    assertThat(adapter.fromJson("""{"label":{"text":"hi"}}"""))
      .isEqualTo(NullableTextLabelConsumer(NullableTextLabel("hi")))
  }

  @Test
  fun genericInlineValueClass() {
    val adapter = moshi.adapter<GenericInlineValueClass<String>>()

    @Language("JSON") val json = """{"value":"hi"}"""
    assertThat(adapter.toJson(GenericInlineValueClass("hi"))).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(GenericInlineValueClass("hi"))
  }

  @JsonClass(generateAdapter = true) data class InlineConsumer(val inline: ValueClass)

  @Test
  fun inlineClassConsumer() {
    val adapter = moshi.adapter<InlineConsumer>()

    val consumer = InlineConsumer(ValueClass(23))

    @Language("JSON") val expectedJson = """{"inline":{"i":23}}"""
    assertThat(adapter.toJson(consumer)).isEqualTo(expectedJson)

    @Language("JSON") val testJson = """{"inline":{"i":42}}"""
    val result = adapter.fromJson(testJson)!!
    assertThat(result.inline.i).isEqualTo(42)
  }

  @Test
  fun valueClassWithInlineValueClassProperty() {
    val adapter = moshi.adapter<ValueClassWithInlineProperty>()

    @Language("JSON") val json = """{"x":1,"inline":{"i":2}}"""
    assertThat(adapter.toJson(ValueClassWithInlineProperty(1, ValueClass(2)))).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(ValueClassWithInlineProperty(1, ValueClass(2)))
    assertThat(adapter.fromJson("""{"x":2}""")).isEqualTo(ValueClassWithInlineProperty(2))
  }

  @Test
  fun valueClassWithNonNullInlineValueClassDefault() {
    val adapter = moshi.adapter<ValueClassWithNonNullInlineDefault>()

    @Language("JSON") val json = """{"x":1,"inline":{"i":2}}"""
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

    @Language("JSON") val json = """{"x":1,"nullable":{"i":2},"nonNull":{"i":3}}"""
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
    val json =
      """{"x":1,"nested":{"inner":{"i":2}},"nullableNested":{"inner":{"i":3}},"unsigned":4,"duration":6}"""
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

    @Language("JSON") val json = """{"x":1,"text":{"text":"c"},"nullableText":{"text":"d"}}"""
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
    assertThat(adapter.fromJson("""{"x":1,"label":{},"inner":{},"int":{}}"""))
      .isEqualTo(
        NullableUnderlyingInlineDefaults(
          1,
          label = NullableTextLabel(null),
          inner = NullableInnerValueClass(null),
          int = NullableIntValueClass(null),
        )
      )
    assertThat(adapter.fromJson("""{"x":1,"nullableLabel":{}}"""))
      .isEqualTo(NullableUnderlyingInlineDefaults(1, nullableLabel = NullableTextLabel(null)))
    assertThat(adapter.fromJson("""{"x":1,"nullableLabel":null}"""))
      .isEqualTo(NullableUnderlyingInlineDefaults(1, nullableLabel = null))

    @Language("JSON")
    val json =
      """{"x":1,"label":{"text":"c"},"nullableLabel":{"text":"d"},"inner":{"inner":{"i":3}},"int":{"i":4}}"""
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
    val json =
      """{"x":1,"text":{"value":"b"},"int":{"value":2},"nullable":{"value":"c"},"nonNullBound":{"value":"e"},"list":{"items":["g"]}}"""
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
    assertThat(adapter.fromJson("""{"x":1,"present":{"inner":{"i":5}}}"""))
      .isEqualTo(TransientInlineParameters(1, present = NestedInlineValueClass(ValueClass(5))))
    assertThat(adapter.toJson(TransientInlineParameters(1)))
      .isEqualTo("""{"x":1,"present":{"inner":{"i":4}}}""")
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
    @Language("JSON")
    val json =
      """{"nested":{"inner":{"i":5}},"generic":{"value":"a"},"label":{},"text":{"text":"b"}}"""
    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
  }

  @Test
  fun inlineValueClassWithNullableUnderlyingInlineDefault() {
    val adapter = moshi.adapter<LabelWrapperValueClass>()

    assertThat(adapter.fromJson("""{}""")).isEqualTo(LabelWrapperValueClass())
    assertThat(adapter.fromJson("""{"label":{}}"""))
      .isEqualTo(LabelWrapperValueClass(NullableTextLabel(null)))
    assertThat(adapter.toJson(LabelWrapperValueClass(NullableTextLabel("b"))))
      .isEqualTo("""{"label":{"text":"b"}}""")
  }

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

  /** An inline value class subtype is written as an object with a type label. */
  @Test
  fun inlineValueClassSealedSubtype() {
    val adapter = moshi.adapter<Shape>()

    val json = """{"type":"point","x":4}"""
    assertThat(adapter.toJson(Shape.Point(4))).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(Shape.Point(4))
  }

  @JsonClass(generateAdapter = true, generator = "sealed:type")
  sealed interface Shape {
    @TypeLabel("point")
    @JvmInline
    @JsonClass(generateAdapter = true)
    value class Point(val x: Int) : Shape

    @TypeLabel("square") @JsonClass(generateAdapter = true) data class Square(val side: Int) : Shape
  }
}

// Has to be outside since value classes are only allowed on top level
// Value cannot be absent for now
@JvmInline @JsonClass(generateAdapter = true) value class ValueClass(val i: Int = 0)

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

// An inline value class declared with the `inline` modifier instead of `@JvmInline`. Kotlin 2.5.0
// ignores `inline` when full value classes are enabled, so this only compiles to an inline value
// class on Kotlin 2.5.20 or later.
@JsonClass(generateAdapter = true) inline value class InlineModifierValueClass(val i: Int = 0)
