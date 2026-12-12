// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.sealed.sample.test

import com.google.common.truth.Truth.assertThat
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.adapter
import dev.zacsweers.moshix.sealed.annotations.TypeLabel
import dev.zacsweers.moshix.sealed.reflect.MetadataMoshiSealedJsonAdapterFactory
import dev.zacsweers.moshix.sealed.reflect.MoshiSealedJsonAdapterFactory
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Inline value classes are written without a type label, so the reflective sealed factories reject
 * them as sealed subtypes. moshi-ir and the KSP processor report the same error at compile time.
 */
@RunWith(Parameterized::class)
class InlineSubtypeTest(private val factory: JsonAdapter.Factory) {

  companion object {
    @JvmStatic
    @Parameterized.Parameters(name = "{0}")
    fun data() = listOf(MoshiSealedJsonAdapterFactory(), MetadataMoshiSealedJsonAdapterFactory())
  }

  @Test
  fun inlineValueClassSubtypeIsAnError() {
    val moshi = Moshi.Builder().add(factory).build()
    try {
      moshi.adapter<InlineShape>()
      fail()
    } catch (expected: IllegalStateException) {
      assertThat(expected)
        .hasMessageThat()
        .contains("Sealed subtype ${InlineShape.Circle::class.java.name} is an inline value class.")
    }
  }

  @JsonClass(generateAdapter = false, generator = "sealed:type")
  sealed interface InlineShape {
    @TypeLabel("circle") @JvmInline value class Circle(val radius: Int) : InlineShape

    @TypeLabel("square") data class Square(val side: Int) : InlineShape
  }
}
