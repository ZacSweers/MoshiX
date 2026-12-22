// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.sealed.runtime.internal

import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import java.lang.reflect.Type

/**
 * Creates adapters for sealed types with `object` subtypes on behalf of a reflective
 * [JsonAdapter.Factory]. Each factory instance owns one of these.
 *
 * Object subtypes need a derived [Moshi] that knows their [ObjectJsonAdapter]s. The derived [Moshi]
 * keeps the owning factory ahead of any adapter added to it, so a subtype that refers back to the
 * sealed type calls the factory again. The factory must call [find] first to resolve that reference
 * to the adapter that is already being created. Otherwise, it would derive another [Moshi] each
 * time and never finish.
 */
public class ObjectSubtypeAdapters {
  /**
   * Adapters being created on this thread, by the derived [Moshi] that can use them. This is keyed
   * by [Moshi] because unrelated instances can share a factory but must not share adapters.
   */
  private val inProgress = ThreadLocal<Map<Moshi, Map<Type, JsonAdapter<*>>>>()

  /** Returns the adapter being created for [type] if [moshi] was derived for it, or null. */
  public fun find(type: Type, moshi: Moshi): JsonAdapter<*>? =
    inProgress.get()?.get(moshi)?.get(type)

  /**
   * Calls [createAdapter] with a [Moshi] derived from [moshi] that supports [objectSubtypes], which
   * maps each object's class to its instance. Uses [moshi] as is if there are none.
   */
  public fun create(
    type: Type,
    moshi: Moshi,
    objectSubtypes: Map<Class<*>, Any>,
    createAdapter: (Moshi) -> JsonAdapter<Any>?,
  ): JsonAdapter<Any>? {
    if (objectSubtypes.isEmpty()) {
      return createAdapter(moshi)
    }

    val derivedMoshi =
      moshi
        .newBuilder()
        .apply {
          for ((subtype, instance) in objectSubtypes) {
            add(subtype, ObjectJsonAdapter(instance))
          }
        }
        .build()
    val deferred = DeferredJsonAdapter()
    val previous = inProgress.get()
    // Inherit the entries of the parent Moshi so that mutually recursive sealed types also resolve
    val adapters = previous?.get(moshi).orEmpty() + (type to deferred)
    inProgress.set(previous.orEmpty() + (derivedMoshi to adapters))
    try {
      return createAdapter(derivedMoshi).also { deferred.delegate = it }
    } finally {
      if (previous == null) {
        inProgress.remove()
      } else {
        inProgress.set(previous)
      }
    }
  }

  /** Stands in for an adapter until its creation finishes, which sets [delegate]. */
  private class DeferredJsonAdapter : JsonAdapter<Any>() {
    var delegate: JsonAdapter<Any>? = null

    override fun fromJson(reader: JsonReader): Any? = requireDelegate().fromJson(reader)

    override fun toJson(writer: JsonWriter, value: Any?) {
      requireDelegate().toJson(writer, value)
    }

    private fun requireDelegate(): JsonAdapter<Any> =
      checkNotNull(delegate) { "JsonAdapter isn't ready" }

    // Avoids the delegate's toString(), which can refer back to this adapter
    override fun toString(): String = "DeferredJsonAdapter"
  }
}
