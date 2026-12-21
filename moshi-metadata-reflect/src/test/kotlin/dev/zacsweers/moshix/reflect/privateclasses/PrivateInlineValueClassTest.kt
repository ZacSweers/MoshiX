// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.reflect.privateclasses

import com.google.common.truth.Truth.assertThat
import com.squareup.moshi.Moshi
import com.squareup.moshi.adapter
import dev.zacsweers.moshix.reflect.MetadataKotlinJsonAdapterFactory
import org.junit.Test

/**
 * Tests for private top-level inline value classes. They compile to JVM classes that are not
 * public, so the factory must make their members accessible. This file is in its own package
 * because the factory can already access such classes in its own package.
 */
class PrivateInlineValueClassTest {
  private val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()

  @Test
  fun privateInlineValueClass() {
    val adapter = moshi.adapter<PrivateLabel>()

    assertThat(adapter.toJson(PrivateLabel("a"))).isEqualTo(""""a"""")
    assertThat(adapter.fromJson(""""a"""")).isEqualTo(PrivateLabel("a"))
  }

  @Test
  fun privateInlineValueClassProperty() {
    val adapter = moshi.adapter<PrivateRow>()

    assertThat(adapter.toJson(PrivateRow(PrivateLabel("a")))).isEqualTo("""{"label":"a"}""")
    assertThat(adapter.fromJson("""{"label":"a"}""")!!.label).isEqualTo(PrivateLabel("a"))
    assertThat(adapter.fromJson("""{}""")!!.label).isEqualTo(PrivateLabel(null))
  }
}

@JvmInline private value class PrivateLabel(val text: String?)

private class PrivateRow(val label: PrivateLabel)
