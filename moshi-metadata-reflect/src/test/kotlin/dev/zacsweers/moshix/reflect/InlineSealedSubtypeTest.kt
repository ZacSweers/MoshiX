// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.reflect

import com.google.common.truth.Truth.assertThat
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import com.squareup.moshi.adapter
import dev.zacsweers.moshix.sealed.annotations.TypeLabel
import dev.zacsweers.moshix.sealed.reflect.MetadataMoshiSealedJsonAdapterFactory
import org.junit.Assert.assertThrows
import org.junit.Test

/** Tests inline value classes as moshi-sealed subtypes. The label goes in the underlying object. */
class InlineSealedSubtypeTest {
  private val moshi =
    Moshi.Builder()
      .add(MetadataMoshiSealedJsonAdapterFactory())
      .addLast(MetadataKotlinJsonAdapterFactory())
      .build()

  data class CircleData(val radius: Int)

  @JvmInline value class CircleBox(val data: CircleData)

  @JsonClass(generateAdapter = false, generator = "sealed:type")
  sealed interface Shape {
    @TypeLabel("circle") @JvmInline value class Circle(val data: CircleData) : Shape

    @TypeLabel("boxed") @JvmInline value class Boxed(val box: CircleBox) : Shape

    @TypeLabel("color") @JvmInline value class Colored(val color: Color) : Shape

    @TypeLabel("square") data class Square(val side: Int) : Shape
  }

  /** Has a different label key, so its label can share an object with the label of [Shape]. */
  @JsonClass(generateAdapter = false, generator = "sealed:color")
  sealed interface Color {
    @TypeLabel("gray") data class Gray(val level: Int) : Color
  }

  @Test
  fun labelIsWrittenIntoUnderlyingObject() {
    val adapter = moshi.adapter<List<Shape>>()
    val shapes =
      listOf(
        Shape.Circle(CircleData(1)),
        Shape.Boxed(CircleBox(CircleData(2))),
        Shape.Colored(Color.Gray(3)),
        Shape.Square(4),
      )
    val json =
      """[{"type":"circle","radius":1},{"type":"boxed","radius":2},{"type":"color","color":"gray","level":3},{"type":"square","side":4}]"""

    assertThat(adapter.toJson(shapes)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(shapes)
    // On its own, the subtype has no label.
    assertThat(moshi.adapter<Shape.Circle>().toJson(Shape.Circle(CircleData(1))))
      .isEqualTo("""{"radius":1}""")
  }

  enum class Size {
    SMALL
  }

  @JvmInline value class IntBox(val value: Int)

  @JsonClass(generateAdapter = false, generator = "sealed:type")
  sealed interface Unsupported {
    @TypeLabel("int") @JvmInline value class OfInt(val value: Int) : Unsupported

    @TypeLabel("string") @JvmInline value class OfString(val value: String) : Unsupported

    @TypeLabel("list") @JvmInline value class OfList(val value: List<CircleData>) : Unsupported

    @TypeLabel("enum") @JvmInline value class OfEnum(val value: Size) : Unsupported

    @TypeLabel("box") @JvmInline value class OfIntBox(val value: IntBox) : Unsupported

    @TypeLabel("map") @JvmInline value class OfMap(val value: Map<String, Int>) : Unsupported

    @TypeLabel("nullable") @JvmInline value class OfNullable(val value: CircleData?) : Unsupported

    @TypeLabel("sealed") @JvmInline value class OfSealed(val value: Shape) : Unsupported
  }

  @Test
  fun unsupportedUnderlyingValues() {
    assertUnsupported<Unsupported.OfInt>("is not written as a JSON object")
    assertUnsupported<Unsupported.OfString>("is not written as a JSON object")
    assertUnsupported<Unsupported.OfList>("is not written as a JSON object")
    assertUnsupported<Unsupported.OfEnum>("is not written as a JSON object")
    assertUnsupported<Unsupported.OfIntBox>("is not written as a JSON object")
    assertUnsupported<Unsupported.OfMap>("is a map")
    assertUnsupported<Unsupported.OfNullable>("can be null")
    assertUnsupported<Unsupported.OfSealed>(
      "is a sealed type that already has a type label with the key 'type'"
    )
  }

  private inline fun <reified T> assertUnsupported(problem: String) {
    val exception = assertThrows(IllegalArgumentException::class.java) { moshi.adapter<T>() }
    assertThat(exception).hasMessageThat().contains("Sealed subtype ${T::class.java.name}")
    assertThat(exception).hasMessageThat().contains("The underlying value $problem")
  }

  /** The factory can't see what a custom adapter writes, so a bare value fails in the writer. */
  @Test
  fun customAdapterWithoutAnObjectFailsToWrite() {
    val customMoshi =
      moshi
        .newBuilder()
        .add(
          CircleData::class.java,
          object : JsonAdapter<CircleData>() {
            override fun fromJson(reader: JsonReader) = CircleData(reader.nextInt())

            override fun toJson(writer: JsonWriter, value: CircleData?) {
              writer.value(value!!.radius)
            }
          },
        )
        .build()
    val adapter = customMoshi.adapter<Shape>()

    assertThrows(IllegalStateException::class.java) {
      adapter.toJson(Shape.Circle(CircleData(1)))
    }
  }
}
