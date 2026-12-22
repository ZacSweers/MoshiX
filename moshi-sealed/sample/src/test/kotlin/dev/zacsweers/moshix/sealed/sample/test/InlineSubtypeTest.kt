// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.sealed.sample.test

import com.google.common.truth.Truth.assertThat
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.adapter
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dev.zacsweers.moshix.sealed.annotations.TypeLabel
import dev.zacsweers.moshix.sealed.reflect.MetadataMoshiSealedJsonAdapterFactory
import dev.zacsweers.moshix.sealed.reflect.MoshiSealedJsonAdapterFactory
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import org.junit.runners.Parameterized.Parameters

/** An inline value class subtype is written as an object with a type label, like other subtypes. */
@RunWith(Parameterized::class)
@ExperimentalStdlibApi
class InlineSubtypeTest(private val type: Type) {

  enum class Type(val moshi: Moshi = Moshi.Builder().build()) {
    REFLECT(
      moshi =
        Moshi.Builder()
          .add(MoshiSealedJsonAdapterFactory())
          .addLast(KotlinJsonAdapterFactory())
          .build()
    ),
    METADATA_REFLECT(
      moshi =
        Moshi.Builder()
          .add(MetadataMoshiSealedJsonAdapterFactory())
          .addLast(KotlinJsonAdapterFactory())
          .build()
    ),
    CODEGEN,
  }

  companion object {
    @JvmStatic
    @Parameters(name = "{0}")
    fun data(): Collection<Array<*>> {
      return listOf(arrayOf(Type.REFLECT), arrayOf(Type.METADATA_REFLECT), arrayOf(Type.CODEGEN))
    }
  }

  @Test
  fun inlineValueClassSubtype() {
    val adapter = type.moshi.adapter<InlineShape>()

    val json = """{"type":"circle","radius":2}"""
    assertThat(adapter.toJson(InlineShape.Circle(2))).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(InlineShape.Circle(2))
  }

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
}
