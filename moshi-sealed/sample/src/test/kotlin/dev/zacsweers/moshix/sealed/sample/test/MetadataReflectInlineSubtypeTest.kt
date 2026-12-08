// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.sealed.sample.test

import com.google.common.truth.Truth.assertThat
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.Moshi
import com.squareup.moshi.adapter
import dev.zacsweers.moshix.reflect.MetadataKotlinJsonAdapterFactory
import dev.zacsweers.moshix.sealed.annotations.TypeLabel
import dev.zacsweers.moshix.sealed.reflect.MetadataMoshiSealedJsonAdapterFactory
import org.junit.Assert.fail
import org.junit.Test

/**
 * Inline value class subtypes are written as their bare underlying value with no type label, like
 * kotlinx.serialization. That JSON cannot be read back as the sealed type.
 */
class MetadataReflectInlineSubtypeTest {
  private val moshi =
    Moshi.Builder()
      .add(MetadataMoshiSealedJsonAdapterFactory())
      .addLast(MetadataKotlinJsonAdapterFactory())
      .build()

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

  @JsonClass(generateAdapter = false, generator = "sealed:type")
  sealed interface InlineShape {
    @TypeLabel("circle") @JvmInline value class Circle(val radius: Int) : InlineShape

    @TypeLabel("square") data class Square(val side: Int) : InlineShape
  }
}
