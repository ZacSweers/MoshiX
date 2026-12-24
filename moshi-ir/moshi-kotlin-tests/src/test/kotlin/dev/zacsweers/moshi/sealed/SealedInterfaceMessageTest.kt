// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshi.sealed

import com.google.common.truth.Truth.assertThat
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.adapter
import dev.zacsweers.moshix.sealed.annotations.DefaultNull
import dev.zacsweers.moshix.sealed.annotations.TypeLabel
import org.junit.Test

@ExperimentalStdlibApi
class SealedInterfaceMessageTest {
  private val moshi: Moshi = Moshi.Builder().build()

  @Test
  fun assertDefaultBehavior() {
    val adapter = moshi.adapter<SealedInterfaceMessage>()
    assertPolymorphicBehavior(
      adapter,
      SealedInterfaceMessage.Success("Okay!"),
      SealedInterfaceMessage.Error(mapOf("order" to 66.0)),
      SealedInterfaceMessage.Unknown,
    )
  }

  @Test
  fun assertDefaultNullBehavior() {
    val adapter = moshi.adapter<MessageWithNullDefault>()
    assertPolymorphicBehavior(
      adapter,
      MessageWithNullDefault.Success("Okay!"),
      MessageWithNullDefault.Error(mapOf("order" to 66.0)),
      null,
    )
  }

  @Test
  fun assertNoDefaultBehavior() {
    val adapter = moshi.adapter<MessageWithNoDefault>()
    assertPolymorphicBehavior(
      adapter,
      MessageWithNoDefault.Success("Okay!"),
      MessageWithNoDefault.Error(mapOf("order" to 66.0)),
      null,
    )
  }

  @Test
  fun recursiveSealedInterfaceWithObjectSubtype() {
    val adapter = moshi.adapter<RecursiveType>()
    val pointer = RecursiveType.PointerType(RecursiveType.StringType("hello, world"))

    assertThat(adapter.toJson(pointer))
      .isEqualTo("""{"type":"pointer","targetType":{"type":"string","s":"hello, world"}}""")
    assertThat(adapter.fromJson("""{"type":"pointer","targetType":{"type":"void"}}"""))
      .isEqualTo(RecursiveType.PointerType(RecursiveType.VoidType))
  }

  @Test
  fun valueClassSubtype() {
    val adapter = moshi.adapter<ShapeHolder>()
    val holder =
      ShapeHolder(
        shape = Shape.Circle(6),
        shapes = listOf(Shape.Square(1), Shape.Circle(2)),
        circle = Shape.Circle(3),
      )

    val json =
      """{"shape":{"type":"circle","radius":6},"shapes":[{"type":"square","side":1},{"type":"circle","radius":2}],"circle":{"radius":3}}"""
    assertThat(adapter.toJson(holder)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(holder)
  }

  /** The type label of an inline subtype goes in the JSON object of its underlying value. */
  @Test
  fun inlineValueClassSubtype() {
    val adapter = moshi.adapter<List<InlineShape>>()
    val shapes =
      listOf(
        InlineShape.Circle(CircleData(1)),
        InlineShape.Boxed(CircleBox(CircleData(2))),
        InlineShape.Colored(Color.Gray(3)),
        InlineShape.Square(4),
      )
    val json =
      """[{"type":"circle","radius":1},{"type":"boxed","radius":2},{"type":"color","color":"gray","level":3},{"type":"square","side":4}]"""

    assertThat(adapter.toJson(shapes)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(shapes)
    // On its own, the subtype has no label.
    assertThat(moshi.adapter<InlineShape.Circle>().toJson(InlineShape.Circle(CircleData(1))))
      .isEqualTo("""{"radius":1}""")
  }

  private fun <T> assertPolymorphicBehavior(
    adapter: JsonAdapter<T>,
    success: T,
    error: T,
    defaultInstance: T?,
  ) {
    assertThat(adapter.fromJson("{\"type\":\"success\",\"value\":\"Okay!\"}")).isEqualTo(success)
    // Test alternates
    assertThat(adapter.fromJson("{\"type\":\"successful\",\"value\":\"Okay!\"}")).isEqualTo(success)
    assertThat(adapter.fromJson("{\"type\":\"error\",\"error_logs\":{\"order\":66}}"))
      .isEqualTo(error)
    assertThat(adapter.fromJson("{\"type\":\"taco\",\"junkdata\":100}"))
      .isSameInstanceAs(defaultInstance)
  }

  @DefaultNull
  @JsonClass(generateAdapter = true, generator = "sealed:type")
  sealed class MessageWithNullDefault {

    @TypeLabel("success", ["successful"])
    @JsonClass(generateAdapter = true)
    data class Success(val value: String) : MessageWithNullDefault()

    @TypeLabel("error")
    @JsonClass(generateAdapter = true)
    data class Error(val error_logs: Map<String, Any>) : MessageWithNullDefault()
  }

  @DefaultNull
  @JsonClass(generateAdapter = true, generator = "sealed:type")
  sealed interface MessageWithNoDefault {

    @TypeLabel("success", ["successful"])
    @JsonClass(generateAdapter = true)
    data class Success(val value: String) : MessageWithNoDefault

    @TypeLabel("error")
    @JsonClass(generateAdapter = true)
    data class Error(val error_logs: Map<String, Any>) : MessageWithNoDefault
  }

  @JsonClass(generateAdapter = true, generator = "sealed:type")
  sealed interface RecursiveType {
    @TypeLabel("void") data object VoidType : RecursiveType

    @TypeLabel("string")
    @JsonClass(generateAdapter = true)
    data class StringType(val s: String) : RecursiveType

    @TypeLabel("pointer")
    @JsonClass(generateAdapter = true)
    data class PointerType(val targetType: RecursiveType) : RecursiveType
  }

  // A sealed hierarchy with a full value class subtype. An inline value class that wraps an Int is
  // a compile error here. The inline-value-classes-disabled project tests one with the option
  // turned
  // off.
  @JsonClass(generateAdapter = true, generator = "sealed:type")
  sealed interface Shape {
    @TypeLabel("circle")
    @JsonClass(generateAdapter = true)
    value class Circle(val radius: Int) : Shape

    @TypeLabel("square") @JsonClass(generateAdapter = true) data class Square(val side: Int) : Shape
  }

  @JsonClass(generateAdapter = true) data class CircleData(val radius: Int)

  @JvmInline @JsonClass(generateAdapter = true) value class CircleBox(val data: CircleData)

  @JsonClass(generateAdapter = true, generator = "sealed:type")
  sealed interface InlineShape {
    @TypeLabel("circle")
    @JvmInline
    @JsonClass(generateAdapter = true)
    value class Circle(val data: CircleData) : InlineShape

    @TypeLabel("boxed")
    @JvmInline
    @JsonClass(generateAdapter = true)
    value class Boxed(val box: CircleBox) : InlineShape

    @TypeLabel("color")
    @JvmInline
    @JsonClass(generateAdapter = true)
    value class Colored(val color: Color) : InlineShape

    @TypeLabel("square")
    @JsonClass(generateAdapter = true)
    data class Square(val side: Int) : InlineShape
  }

  /** Has a different label key, so its label can share an object with [InlineShape]'s label. */
  @JsonClass(generateAdapter = true, generator = "sealed:color")
  sealed interface Color {
    @TypeLabel("gray") @JsonClass(generateAdapter = true) data class Gray(val level: Int) : Color
  }

  @JsonClass(generateAdapter = true)
  data class ShapeHolder(val shape: Shape, val shapes: List<Shape>, val circle: Shape.Circle)

  @DefaultNull
  @JsonClass(generateAdapter = true, generator = "sealed:type")
  internal sealed interface MessageWithInternalVisibilityModifier {

    @TypeLabel("success", ["successful"])
    @JsonClass(generateAdapter = true)
    data class Success(val value: String) : MessageWithInternalVisibilityModifier

    @TypeLabel("error")
    @JsonClass(generateAdapter = true)
    data class Error(val error_logs: Map<String, Any>) : MessageWithInternalVisibilityModifier
  }
}
