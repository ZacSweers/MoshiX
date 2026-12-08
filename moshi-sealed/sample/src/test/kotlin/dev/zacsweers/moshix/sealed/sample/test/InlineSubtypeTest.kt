// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.sealed.sample.test

import com.google.common.truth.Truth.assertThat
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.Moshi
import com.squareup.moshi.adapter
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dev.zacsweers.moshix.reflect.MetadataKotlinJsonAdapterFactory
import dev.zacsweers.moshix.sealed.annotations.TypeLabel
import dev.zacsweers.moshix.sealed.reflect.MetadataMoshiSealedJsonAdapterFactory
import dev.zacsweers.moshix.sealed.reflect.MoshiSealedJsonAdapterFactory
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Sealed types with an inline value class subtype, for each sealed adapter paired with each subtype
 * adapter.
 *
 * MoshiX's `moshi-metadata-reflect` writes an inline value class as its bare underlying value, like
 * kotlinx.serialization. The sealed adapter then writes it with no type label, and that JSON cannot
 * be read back as the sealed type. Upstream `moshi-kotlin` writes an object, so the sealed adapter
 * writes it with its label and it round-trips.
 */
@RunWith(Parameterized::class)
class InlineSubtypeTest(private val type: Type) {

  enum class Type(val sealedFactory: JsonAdapter.Factory?, val unboxes: Boolean) {
    KSP_METADATA_REFLECT(sealedFactory = null, unboxes = true),
    REFLECT_METADATA_REFLECT(MoshiSealedJsonAdapterFactory(), unboxes = true),
    METADATA_METADATA_REFLECT(MetadataMoshiSealedJsonAdapterFactory(), unboxes = true),
    KSP_UPSTREAM(sealedFactory = null, unboxes = false),
    REFLECT_UPSTREAM(MoshiSealedJsonAdapterFactory(), unboxes = false),
    METADATA_UPSTREAM(MetadataMoshiSealedJsonAdapterFactory(), unboxes = false);

    val moshi: Moshi
      get() =
        Moshi.Builder()
          .apply { sealedFactory?.let { add(it) } }
          .addLast(
            if (unboxes) {
              MetadataKotlinJsonAdapterFactory()
            } else {
              KotlinJsonAdapterFactory()
            }
          )
          .build()
  }

  companion object {
    @JvmStatic @Parameterized.Parameters(name = "{0}") fun data() = Type.entries
  }

  @Test
  fun inlineValueClassSubtype() {
    val adapter = type.moshi.adapter<List<InlineShape>>()
    val value = listOf(InlineShape.Square(1), InlineShape.Circle(2))
    val json = adapter.toJson(value)

    if (type.unboxes) {
      assertThat(json).isEqualTo("""[{"type":"square","side":1},2]""")
      try {
        adapter.fromJson(json)
        fail()
      } catch (expected: JsonDataException) {
        assertThat(expected).hasMessageThat().contains("BEGIN_OBJECT")
      }
    } else {
      assertThat(json).isEqualTo("""[{"type":"square","side":1},{"type":"circle","radius":2}]""")
      assertThat(adapter.fromJson(json)).isEqualTo(value)
    }
  }

  @JsonClass(generateAdapter = true, generator = "sealed:type")
  sealed interface InlineShape {
    @TypeLabel("circle") @JvmInline value class Circle(val radius: Int) : InlineShape

    @TypeLabel("square") data class Square(val side: Int) : InlineShape
  }
}
