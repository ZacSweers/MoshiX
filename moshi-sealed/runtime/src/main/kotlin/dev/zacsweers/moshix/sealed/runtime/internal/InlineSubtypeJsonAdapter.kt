// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.sealed.runtime.internal

import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi

/**
 * Wraps the polymorphic [delegate] adapter of a sealed type that has inline value class subtypes.
 *
 * MoshiX writes an inline value class as its bare underlying value, like kotlinx.serialization. A
 * bare value has no place for a type label, so this adapter writes it with no label. Like
 * kotlinx.serialization, JSON written this way cannot be read back as the sealed type.
 *
 * Other adapters, such as upstream Moshi's, write an inline value class as a JSON object. When the
 * adapter for one of [inlineSubtypes] writes an object, this adapter writes it with its label
 * through [delegate], so it still round-trips. Reading always goes through [delegate].
 *
 * Generated sealed adapters and reflective sealed adapter factories use this. It is not public API.
 */
public class InlineSubtypeJsonAdapter<T>(
  private val delegate: JsonAdapter<T>,
  private val moshi: Moshi,
  vararg inlineSubtypes: Class<*>,
) : JsonAdapter<T>() {
  private val inlineSubtypes = inlineSubtypes.toSet()

  override fun fromJson(reader: JsonReader): T? = delegate.fromJson(reader)

  override fun toJson(writer: JsonWriter, value: T?) {
    if (value == null || value.javaClass !in inlineSubtypes) {
      delegate.toJson(writer, value)
      return
    }
    // Look up lazily. Moshi caches adapters, and a subtype can refer back to the sealed type.
    val jsonValue = moshi.adapter<Any>(value.javaClass).toJsonValue(value)
    if (jsonValue is Map<*, *>) {
      delegate.toJson(writer, value)
    } else {
      writer.jsonValue(jsonValue)
    }
  }

  override fun toString(): String = "InlineSubtypeJsonAdapter($delegate)"
}
