// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.reflect

import com.google.common.truth.Truth.assertThat
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import com.squareup.moshi.adapter
import kotlin.jvm.internal.DefaultConstructorMarker
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import org.junit.Assert.fail
import org.junit.Test

/**
 * Tests for a [MetadataKotlinJsonAdapterFactory] with `inlineValueClasses` set to false. It reads
 * and writes inline value classes as JSON objects, like MoshiX 0.39.1 and earlier.
 */
class InlineValueClassObjectFormTest {
  @Test
  fun inlineValueClassParameterWithDefaults() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<InlineValueClassWithDefaults>()

    val withDefault = adapter.fromJson("""{"inline":{"i":5}}""")!!
    assertThat(withDefault.inline).isEqualTo(InlineValueClass(5))
    assertThat(withDefault.n).isEqualTo(1)

    val explicit = adapter.fromJson("""{"inline":{"i":5},"n":7}""")!!
    assertThat(explicit.inline).isEqualTo(InlineValueClass(5))
    assertThat(explicit.n).isEqualTo(7)

    val value = InlineValueClassWithDefaults(InlineValueClass(3), 4)
    val json = adapter.toJson(value)
    assertThat(json).isEqualTo("""{"inline":{"i":3},"n":4}""")
    assertThat(adapter.fromJson(json)).isEqualTo(value)
  }

  @JvmInline value class InlineValueClass(val i: Int = 0)

  data class InlineValueClassWithDefaults(val inline: InlineValueClass, val n: Int = 1)

  @Test
  fun inlineValueClass() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<TopLevelInlineValueClass>()

    assertThat(adapter.toJson(TopLevelInlineValueClass(5))).isEqualTo("""{"i":5}""")
    assertThat(adapter.fromJson("""{"i":6}""")).isEqualTo(TopLevelInlineValueClass(6))
    assertThat(adapter.fromJson("""{}""")).isEqualTo(TopLevelInlineValueClass())
  }

  @Test
  fun valueClassWithInlineValueClassProperty() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<ValueClassWithInlineProperty>()

    val json = """{"x":1,"inline":{"i":2}}"""
    val value = ValueClassWithInlineProperty(1, TopLevelInlineValueClass(2))
    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
    assertThat(adapter.fromJson("""{"x":2}""")).isEqualTo(ValueClassWithInlineProperty(2))
  }

  data class DataClassWithInlineDefaults(
    val x: Int,
    val nullable: TopLevelInlineValueClass? = null,
    val nonNull: TopLevelInlineValueClass = TopLevelInlineValueClass(1),
  )

  @Test
  fun dataClassWithInlineValueClassDefaults() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<DataClassWithInlineDefaults>()

    val json = """{"x":1,"nullable":{"i":2},"nonNull":{"i":3}}"""
    val value =
      DataClassWithInlineDefaults(1, TopLevelInlineValueClass(2), TopLevelInlineValueClass(3))
    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
    assertThat(adapter.fromJson("""{"x":2}""")).isEqualTo(DataClassWithInlineDefaults(2))
  }

  class TopLevelInlineValueClassConsumer(val inline: TopLevelInlineValueClass)

  @Test
  fun inlineValueClassConsumer() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<TopLevelInlineValueClassConsumer>()

    val json = """{"inline":{"i":1}}"""
    val decoded = adapter.fromJson(json)!!
    assertThat(decoded.inline).isEqualTo(TopLevelInlineValueClass(1))
    assertThat(adapter.toJson(decoded)).isEqualTo(json)
  }

  /**
   * Nested and top-level inline value classes must serialize the same way. KM names a nested class
   * `pkg/Outer.Inner`, which must map to the JVM binary name `pkg.Outer$Inner` for detection.
   */
  @Test
  fun nestedAndTopLevelInlineValueClassesMatch() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val nestedAdapter = moshi.adapter<NestedInlineValueClassConsumer>()
    val topLevelAdapter = moshi.adapter<TopLevelInlineValueClassConsumer>()

    val nestedJson = nestedAdapter.toJson(NestedInlineValueClassConsumer(InlineValueClass(3)))
    val topLevelJson =
      topLevelAdapter.toJson(TopLevelInlineValueClassConsumer(TopLevelInlineValueClass(3)))
    assertThat(nestedJson).isEqualTo("""{"inline":{"i":3}}""")
    assertThat(topLevelJson).isEqualTo(nestedJson)

    assertThat(nestedAdapter.fromJson("""{"inline":{"i":42}}"""))
      .isEqualTo(NestedInlineValueClassConsumer(InlineValueClass(42)))
    assertThat(topLevelAdapter.fromJson("""{"inline":{"i":42}}""")!!.inline)
      .isEqualTo(TopLevelInlineValueClass(42))
  }

  data class NestedInlineValueClassConsumer(val inline: InlineValueClass)

  // Body properties of nullable inline value class types. On the JVM, a `Label?` that wraps a
  // `String?` is a boxed `Label`, and a `Label?` that wraps a `String` is a bare `String`. Nested
  // classes are tested too because a nested class detection bug used to hide bugs here.

  class NestedNullableTextRow {
    @JvmInline value class Label(val text: String?)

    var label: Label? = null
  }

  class TopLevelNullableTextRow {
    var label: TopLevelNullableTextLabel? = null
  }

  class NestedTextRow {
    @JvmInline value class Label(val text: String)

    var label: Label? = null
  }

  class TopLevelTextRow {
    var label: TopLevelTextLabel? = null
  }

  data class NestedNullableTextConstructorRow(
    val label: NestedNullableTextRow.Label? = NestedNullableTextRow.Label("default")
  )

  @Test
  fun nestedNullableUnderlyingValueClassBodyPropertyWrite() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<NestedNullableTextRow>()
    fun row(label: NestedNullableTextRow.Label?) =
      NestedNullableTextRow().apply { this.label = label }

    assertThat(adapter.toJson(row(null))).isEqualTo("""{}""")
    assertThat(adapter.toJson(row(NestedNullableTextRow.Label(null)))).isEqualTo("""{"label":{}}""")
    assertThat(adapter.toJson(row(NestedNullableTextRow.Label("hi"))))
      .isEqualTo("""{"label":{"text":"hi"}}""")

    val serializeNulls = adapter.serializeNulls()
    assertThat(serializeNulls.toJson(row(null))).isEqualTo("""{"label":null}""")
    assertThat(serializeNulls.toJson(row(NestedNullableTextRow.Label(null))))
      .isEqualTo("""{"label":{"text":null}}""")
  }

  @Test
  fun nestedNullableUnderlyingValueClassBodyPropertyRead() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<NestedNullableTextRow>()

    assertThat(adapter.fromJson("""{}""")!!.label).isNull()
    assertThat(adapter.fromJson("""{"label":null}""")!!.label).isNull()
    assertThat(adapter.fromJson("""{"label":{}}""")!!.label)
      .isEqualTo(NestedNullableTextRow.Label(null))
    assertThat(adapter.fromJson("""{"label":{"text":null}}""")!!.label)
      .isEqualTo(NestedNullableTextRow.Label(null))
    assertThat(adapter.fromJson("""{"label":{"text":"hi"}}""")!!.label)
      .isEqualTo(NestedNullableTextRow.Label("hi"))
  }

  @Test
  fun topLevelNullableUnderlyingValueClassBodyPropertyWrite() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<TopLevelNullableTextRow>()
    fun row(label: TopLevelNullableTextLabel?) =
      TopLevelNullableTextRow().apply { this.label = label }

    assertThat(adapter.toJson(row(null))).isEqualTo("""{}""")
    assertThat(adapter.toJson(row(TopLevelNullableTextLabel(null)))).isEqualTo("""{"label":{}}""")
    assertThat(adapter.toJson(row(TopLevelNullableTextLabel("hi"))))
      .isEqualTo("""{"label":{"text":"hi"}}""")

    val serializeNulls = adapter.serializeNulls()
    assertThat(serializeNulls.toJson(row(null))).isEqualTo("""{"label":null}""")
    assertThat(serializeNulls.toJson(row(TopLevelNullableTextLabel(null))))
      .isEqualTo("""{"label":{"text":null}}""")
  }

  @Test
  fun topLevelNullableUnderlyingValueClassBodyPropertyRead() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<TopLevelNullableTextRow>()

    assertThat(adapter.fromJson("""{}""")!!.label).isNull()
    assertThat(adapter.fromJson("""{"label":null}""")!!.label).isNull()
    assertThat(adapter.fromJson("""{"label":{}}""")!!.label)
      .isEqualTo(TopLevelNullableTextLabel(null))
    assertThat(adapter.fromJson("""{"label":{"text":null}}""")!!.label)
      .isEqualTo(TopLevelNullableTextLabel(null))
    assertThat(adapter.fromJson("""{"label":{"text":"hi"}}""")!!.label)
      .isEqualTo(TopLevelNullableTextLabel("hi"))
  }

  /** `moshi-kotlin` 1.15.2 writes a null property of this shape as `{"label":{}}`. */
  @Test
  fun nestedNonNullUnderlyingValueClassBodyPropertyWrite() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<NestedTextRow>()
    fun row(label: NestedTextRow.Label?) = NestedTextRow().apply { this.label = label }

    assertThat(adapter.toJson(row(null))).isEqualTo("""{}""")
    assertThat(adapter.serializeNulls().toJson(row(null))).isEqualTo("""{"label":null}""")
    assertThat(adapter.toJson(row(NestedTextRow.Label("hi"))))
      .isEqualTo("""{"label":{"text":"hi"}}""")
  }

  @Test
  fun nestedNonNullUnderlyingValueClassBodyPropertyRead() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<NestedTextRow>()

    assertThat(adapter.fromJson("""{}""")!!.label).isNull()
    assertThat(adapter.fromJson("""{"label":null}""")!!.label).isNull()
    assertThat(adapter.fromJson("""{"label":{"text":"hi"}}""")!!.label)
      .isEqualTo(NestedTextRow.Label("hi"))
    try {
      adapter.fromJson("""{"label":{}}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().isEqualTo("Required value 'text' missing at \$.label")
    }
  }

  /** `moshi-kotlin` 1.15.2 writes a null property of this shape as `{"label":{}}`. */
  @Test
  fun topLevelNonNullUnderlyingValueClassBodyPropertyWrite() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<TopLevelTextRow>()
    fun row(label: TopLevelTextLabel?) = TopLevelTextRow().apply { this.label = label }

    assertThat(adapter.toJson(row(null))).isEqualTo("""{}""")
    assertThat(adapter.serializeNulls().toJson(row(null))).isEqualTo("""{"label":null}""")
    assertThat(adapter.toJson(row(TopLevelTextLabel("hi"))))
      .isEqualTo("""{"label":{"text":"hi"}}""")
  }

  @Test
  fun topLevelNonNullUnderlyingValueClassBodyPropertyRead() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<TopLevelTextRow>()

    assertThat(adapter.fromJson("""{}""")!!.label).isNull()
    assertThat(adapter.fromJson("""{"label":null}""")!!.label).isNull()
    assertThat(adapter.fromJson("""{"label":{"text":"hi"}}""")!!.label)
      .isEqualTo(TopLevelTextLabel("hi"))
    try {
      adapter.fromJson("""{"label":{}}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().isEqualTo("Required value 'text' missing at \$.label")
    }
  }

  @Test
  fun nullableUnderlyingValueClassConstructorPropertyWrite() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<NestedNullableTextConstructorRow>()

    assertThat(adapter.toJson(NestedNullableTextConstructorRow(null))).isEqualTo("""{}""")
    assertThat(adapter.toJson(NestedNullableTextConstructorRow(NestedNullableTextRow.Label(null))))
      .isEqualTo("""{"label":{}}""")
    assertThat(adapter.toJson(NestedNullableTextConstructorRow(NestedNullableTextRow.Label("hi"))))
      .isEqualTo("""{"label":{"text":"hi"}}""")
  }

  @Test
  fun nullableUnderlyingValueClassConstructorPropertyRead() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<NestedNullableTextConstructorRow>()

    assertThat(adapter.fromJson("""{}""")).isEqualTo(NestedNullableTextConstructorRow())
    assertThat(adapter.fromJson("""{"label":null}"""))
      .isEqualTo(NestedNullableTextConstructorRow(null))
    assertThat(adapter.fromJson("""{"label":{}}"""))
      .isEqualTo(NestedNullableTextConstructorRow(NestedNullableTextRow.Label(null)))
    assertThat(adapter.fromJson("""{"label":{"text":"hi"}}"""))
      .isEqualTo(NestedNullableTextConstructorRow(NestedNullableTextRow.Label("hi")))
  }

  /** A non-null property that holds `Label(null)` is written as a label, not as `null`. */
  @Test
  fun nullableUnderlyingValueClassNonNullProperty() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()

    val constructorAdapter = moshi.adapter<NonNullLabelConstructorRow>()
    val constructorRow = NonNullLabelConstructorRow(TopLevelNullableTextLabel(null))
    assertThat(constructorAdapter.toJson(constructorRow)).isEqualTo("""{"label":{}}""")
    assertThat(constructorAdapter.serializeNulls().toJson(constructorRow))
      .isEqualTo("""{"label":{"text":null}}""")
    assertThat(constructorAdapter.fromJson("""{"label":{}}""")).isEqualTo(constructorRow)

    val bodyAdapter = moshi.adapter<NonNullLabelBodyRow>()
    val bodyRow = bodyAdapter.fromJson("""{"label":{}}""")!!
    assertThat(bodyRow.label).isEqualTo(TopLevelNullableTextLabel(null))
    assertThat(bodyAdapter.toJson(bodyRow)).isEqualTo("""{"label":{}}""")
  }

  data class NonNullLabelConstructorRow(val label: TopLevelNullableTextLabel)

  class NonNullLabelBodyRow {
    var label: TopLevelNullableTextLabel = TopLevelNullableTextLabel("default")
  }

  data class PrimitiveInlineDefaults(
    val x: Int,
    val nested: NestedInlineValueClass = NestedInlineValueClass(TopLevelInlineValueClass(1)),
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
        .add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false))
        .build()
    val adapter = moshi.adapter<PrimitiveInlineDefaults>()

    val json =
      """{"x":1,"nested":{"inner":{"i":2}},"nullableNested":{"inner":{"i":3}},"unsigned":4,"duration":6}"""
    val value =
      PrimitiveInlineDefaults(
        1,
        NestedInlineValueClass(TopLevelInlineValueClass(2)),
        NestedInlineValueClass(TopLevelInlineValueClass(3)),
        4u,
        6.milliseconds,
      )
    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
    assertThat(adapter.fromJson("""{"x":2}""")).isEqualTo(PrimitiveInlineDefaults(2))
  }

  data class NullableUnderlyingInlineDefaults(
    val x: Int,
    val label: TopLevelNullableTextLabel = TopLevelNullableTextLabel("a"),
    val nullableLabel: TopLevelNullableTextLabel? = TopLevelNullableTextLabel("b"),
    val inner: NullableInnerValueClass = NullableInnerValueClass(TopLevelInlineValueClass(1)),
    val int: NullableIntValueClass = NullableIntValueClass(2),
    val text: TopLevelTextLabel = TopLevelTextLabel("c"),
  )

  /**
   * An inline value class whose underlying type is nullable is unboxed in the primary constructor
   * and boxed in the synthetic defaults constructor.
   */
  @Test
  fun inlineValueClassDefaultsWithNullableUnderlyingTypes() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<NullableUnderlyingInlineDefaults>()

    assertThat(adapter.fromJson("""{"x":1}""")).isEqualTo(NullableUnderlyingInlineDefaults(1))
    assertThat(adapter.fromJson("""{"x":1,"label":{},"inner":{},"int":{}}"""))
      .isEqualTo(
        NullableUnderlyingInlineDefaults(
          1,
          label = TopLevelNullableTextLabel(null),
          inner = NullableInnerValueClass(null),
          int = NullableIntValueClass(null),
        )
      )
    assertThat(adapter.fromJson("""{"x":1,"nullableLabel":{}}"""))
      .isEqualTo(
        NullableUnderlyingInlineDefaults(1, nullableLabel = TopLevelNullableTextLabel(null))
      )
    assertThat(adapter.fromJson("""{"x":1,"nullableLabel":null}"""))
      .isEqualTo(NullableUnderlyingInlineDefaults(1, nullableLabel = null))

    val json =
      """{"x":1,"label":{"text":"d"},"nullableLabel":{"text":"e"},"inner":{"inner":{"i":3}},"int":{"i":4},"text":{"text":"f"}}"""
    val value =
      NullableUnderlyingInlineDefaults(
        1,
        TopLevelNullableTextLabel("d"),
        TopLevelNullableTextLabel("e"),
        NullableInnerValueClass(TopLevelInlineValueClass(3)),
        NullableIntValueClass(4),
        TopLevelTextLabel("f"),
      )
    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
    assertThat(
        adapter.toJson(
          NullableUnderlyingInlineDefaults(
            1,
            TopLevelNullableTextLabel(null),
            TopLevelNullableTextLabel(null),
            NullableInnerValueClass(null),
            NullableIntValueClass(null),
          )
        )
      )
      .isEqualTo(
        """{"x":1,"label":{},"nullableLabel":{},"inner":{},"int":{},"text":{"text":"c"}}"""
      )
  }

  /**
   * The secondary constructor has the JVM signature that the primary one's defaults constructor
   * would have if its `label` parameter were unboxed. The adapter must call the primary one's.
   */
  data class InlineDefaultsWithSecondaryConstructor(
    val x: Int,
    val label: TopLevelNullableTextLabel = TopLevelNullableTextLabel("a"),
  ) {
    @Suppress("UNUSED_PARAMETER")
    constructor(
      x: Int,
      label: String?,
      mask: Int,
      marker: DefaultConstructorMarker?,
    ) : this(x, TopLevelNullableTextLabel("secondary"))
  }

  @Test
  fun inlineValueClassDefaultsWithSecondaryConstructor() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<InlineDefaultsWithSecondaryConstructor>()

    assertThat(adapter.fromJson("""{"x":1}"""))
      .isEqualTo(InlineDefaultsWithSecondaryConstructor(1, TopLevelNullableTextLabel("a")))
    assertThat(adapter.fromJson("""{"x":1,"label":{"text":"b"}}"""))
      .isEqualTo(InlineDefaultsWithSecondaryConstructor(1, TopLevelNullableTextLabel("b")))
  }

  data class GenericInlineDefaults(
    val x: Int,
    val box: GenericInlineValueClass<String> = GenericInlineValueClass("a"),
    val nonNullBox: NonNullGenericInlineValueClass<String> = NonNullGenericInlineValueClass("b"),
  )

  /** The defaults constructor takes a boxed `box` and an unboxed `nonNullBox`. */
  @Test
  fun genericInlineValueClassDefaults() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<GenericInlineDefaults>()

    val json = """{"x":1,"box":{"value":"c"},"nonNullBox":{"value":"d"}}"""
    val value =
      GenericInlineDefaults(1, GenericInlineValueClass("c"), NonNullGenericInlineValueClass("d"))
    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
    assertThat(adapter.fromJson("""{"x":2}""")).isEqualTo(GenericInlineDefaults(2))
  }

  data class GenericInlineProperties(
    val int: GenericInlineValueClass<Int>,
    val list: ListInlineValueClass<String>,
    val inline: GenericInlineValueClass<TopLevelInlineValueClass>,
    val map: GenericInlineValueClass<Map<String, Int>>,
    val nested: NestedGenericInlineValueClass<Int>,
  ) {
    var body: GenericInlineValueClass<Int> = GenericInlineValueClass(0)
  }

  @JvmInline value class NestedGenericInlineValueClass<T>(val value: T)

  /**
   * The JVM stores a non-null generic inline value class unboxed, with no type argument. The
   * adapter reads the type argument from Kotlin metadata.
   */
  @Test
  fun genericInlineValueClassProperties() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<GenericInlineProperties>()

    val json =
      """{"int":{"value":1},"list":{"items":["a"]},"inline":{"value":{"i":2}},"map":{"value":{"k":3}},"nested":{"value":4},"body":{"value":5}}"""
    val value =
      GenericInlineProperties(
        GenericInlineValueClass(1),
        ListInlineValueClass(listOf("a")),
        GenericInlineValueClass(TopLevelInlineValueClass(2)),
        GenericInlineValueClass(mapOf("k" to 3)),
        NestedGenericInlineValueClass(4),
      )
    value.body = GenericInlineValueClass(5)
    assertThat(adapter.toJson(value)).isEqualTo(json)

    val read = adapter.fromJson(json)!!
    assertThat(read).isEqualTo(value)
    // These fail if the adapter read a type argument as a Double. The values are compared as
    // `Any`, because Kotlin converts any `Number` when it reads one as an `Int`.
    assertThat(read.int.value as Any).isEqualTo(1)
    assertThat(read.map.value.getValue("k") as Any).isEqualTo(3)
    assertThat(read.nested.value as Any).isEqualTo(4)
    assertThat(read.body.value as Any).isEqualTo(5)
  }

  data class GenericInlineHolder<T>(val box: GenericInlineValueClass<T>)

  @Test
  fun genericInlineValueClassPropertyWithTypeParameter() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<GenericInlineHolder<Int>>()

    val json = """{"box":{"value":1}}"""
    assertThat(adapter.toJson(GenericInlineHolder(GenericInlineValueClass(1)))).isEqualTo(json)
    assertThat(adapter.fromJson(json)!!.box.value as Any).isEqualTo(1)
  }

  open class GenericInlineBase<T> {
    var boxes: GenericInlineValueClass<List<T>> = GenericInlineValueClass(emptyList())
  }

  class GenericInlineSub<X, Y>(val x: X) : GenericInlineBase<Y>()

  /** The type parameter of an inherited property belongs to the superclass. */
  @Test
  fun genericInlineValueClassPropertyFromSuperclass() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<GenericInlineSub<String, Int>>()

    val json = """{"x":"a","boxes":{"value":[1,2]}}"""
    val read = adapter.fromJson(json)!!
    assertThat(read.x).isEqualTo("a")
    assertThat(read.boxes.value[0] as Any).isEqualTo(1)
    assertThat(adapter.toJson(read)).isEqualTo(json)
  }

  data class NullableGenericInlineConsumer(
    val box: GenericInlineValueClass<Int>?,
    val absent: GenericInlineValueClass<String>? = null,
  )

  /** The JVM stores a nullable generic inline value class boxed, with its type argument. */
  @Test
  fun nullableGenericInlineValueClassProperty() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<NullableGenericInlineConsumer>()

    val json = """{"box":{"value":4}}"""
    assertThat(adapter.toJson(NullableGenericInlineConsumer(GenericInlineValueClass(4))))
      .isEqualTo(json)
    val read = adapter.fromJson(json)!!
    // Fails if the adapter read the type argument as a Double. The value is compared as `Any`,
    // because Kotlin converts any `Number` when it reads one as an `Int`.
    assertThat(read.box!!.value as Any).isEqualTo(4)
    assertThat(read.absent).isNull()
  }

  data class TransientInlineParameters(
    val x: Int,
    @Transient val inline: TopLevelInlineValueClass = TopLevelInlineValueClass(1),
    @Transient
    val nested: NestedInlineValueClass = NestedInlineValueClass(TopLevelInlineValueClass(2)),
    @Transient val text: TopLevelTextLabel = TopLevelTextLabel("a"),
    @Transient val label: TopLevelNullableTextLabel = TopLevelNullableTextLabel("b"),
    @Transient val generic: GenericInlineValueClass<String> = GenericInlineValueClass("c"),
    @Transient val unsigned: UInt = 3u,
    val present: NestedInlineValueClass = NestedInlineValueClass(TopLevelInlineValueClass(4)),
  )

  @Test
  fun transientInlineValueClassParameters() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<TransientInlineParameters>()

    assertThat(adapter.fromJson("""{"x":1}""")).isEqualTo(TransientInlineParameters(1))
    assertThat(adapter.fromJson("""{"x":1,"present":{"inner":{"i":5}}}"""))
      .isEqualTo(
        TransientInlineParameters(
          1,
          present = NestedInlineValueClass(TopLevelInlineValueClass(5)),
        )
      )
    assertThat(adapter.toJson(TransientInlineParameters(1)))
      .isEqualTo("""{"x":1,"present":{"inner":{"i":4}}}""")
  }

  /** The static constructor of an inline value class also has a boxed defaults parameter. */
  @Test
  fun inlineValueClassWithNullableUnderlyingInlineDefault() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<LabelWrapperValueClass>()

    assertThat(adapter.fromJson("""{}""")).isEqualTo(LabelWrapperValueClass())
    assertThat(adapter.fromJson("""{"label":{}}"""))
      .isEqualTo(LabelWrapperValueClass(TopLevelNullableTextLabel(null)))
    assertThat(adapter.toJson(LabelWrapperValueClass(TopLevelNullableTextLabel("b"))))
      .isEqualTo("""{"label":{"text":"b"}}""")
  }

  @Test
  fun inlineValueClassWithIgnoredProperty() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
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

  /** An inline value class subtype of a moshi-sealed type is written as an object. */
  @Test
  fun inlineValueClassSealedSubtype() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory(inlineValueClasses = false)).build()
    val adapter = moshi.adapter<SealedShape.Circle>()

    assertThat(adapter.toJson(SealedShape.Circle(2))).isEqualTo("""{"radius":2}""")
    assertThat(adapter.fromJson("""{"radius":2}""")).isEqualTo(SealedShape.Circle(2))
  }

  @JsonClass(generateAdapter = false, generator = "sealed:type")
  sealed interface SealedShape {
    @JvmInline value class Circle(val radius: Int) : SealedShape
  }
}
