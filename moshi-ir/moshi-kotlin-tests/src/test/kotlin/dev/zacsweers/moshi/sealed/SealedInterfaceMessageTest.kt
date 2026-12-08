// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshi.sealed

import com.google.common.truth.Truth.assertThat
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.Moshi
import com.squareup.moshi.adapter
import dev.zacsweers.moshix.sealed.annotations.DefaultNull
import dev.zacsweers.moshix.sealed.annotations.TypeLabel
import org.junit.Assert.fail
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

  /**
   * Inline value class subtypes are written as their bare underlying value with no type label, like
   * kotlinx.serialization. That JSON cannot be read back as the sealed type.
   */
  @Test
  fun inlineValueClassSubtype() {
    val adapter = moshi.adapter<List<InlineShape>>()

    val json = adapter.toJson(listOf(InlineShape.Square(1), InlineShape.Circle(2)))
    assertThat(json).isEqualTo("""[{"type":"square","side":1},2]""")
    assertThat(adapter.fromJson("""[{"type":"square","side":1}]"""))
      .isEqualTo(listOf(InlineShape.Square(1)))
    try {
      adapter.fromJson(json)
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().contains("BEGIN_OBJECT")
    }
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

  // A sealed hierarchy with a full value class subtype.
  @JsonClass(generateAdapter = true, generator = "sealed:type")
  sealed interface Shape {
    @TypeLabel("circle")
    @JsonClass(generateAdapter = true)
    value class Circle(val radius: Int) : Shape

    @TypeLabel("square") @JsonClass(generateAdapter = true) data class Square(val side: Int) : Shape
  }

  // A sealed hierarchy with an inline value class subtype.
  @JsonClass(generateAdapter = true, generator = "sealed:type")
  sealed interface InlineShape {
    @TypeLabel("circle")
    @JvmInline
    @JsonClass(generateAdapter = true)
    value class Circle(val radius: Int) : InlineShape

    @TypeLabel("square")
    @JsonClass(generateAdapter = true)
    data class Square(val side: Int) : InlineShape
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
