// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.sealed.sample.test

import com.google.common.truth.Truth.assertThat
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import com.squareup.moshi.adapter
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dev.zacsweers.moshix.sealed.annotations.TypeLabel
import dev.zacsweers.moshix.sealed.reflect.MetadataMoshiSealedJsonAdapterFactory
import dev.zacsweers.moshix.sealed.reflect.MoshiSealedJsonAdapterFactory
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
@ExperimentalStdlibApi
class ReflectOnlyTests(private val type: Type) {

  enum class Type(val newSealedFactory: () -> JsonAdapter.Factory) {
    REFLECT(::MoshiSealedJsonAdapterFactory),
    METADATA_REFLECT(::MetadataMoshiSealedJsonAdapterFactory),
  }

  companion object {
    @JvmStatic
    @Parameterized.Parameters(name = "{0}")
    fun data(): Collection<Array<*>> {
      return listOf(arrayOf(Type.REFLECT), arrayOf(Type.METADATA_REFLECT))
    }
  }

  private val moshi: Moshi =
    Moshi.Builder().add(type.newSealedFactory()).addLast(KotlinJsonAdapterFactory()).build()

  @Test
  fun duplicateLabels() {
    try {
      moshi.adapter<DuplicateLabels>()
      fail()
    } catch (e: IllegalStateException) {
      assertThat(e).hasMessageThat().contains("Duplicate label")
    }
  }

  @JsonClass(generateAdapter = false, generator = "sealed:type")
  sealed class DuplicateLabels {
    @TypeLabel("a") class TypeA : DuplicateLabels()

    @TypeLabel("a") class TypeB : DuplicateLabels()
  }

  @Test
  fun duplicateAlternateLabels() {
    try {
      moshi.adapter<DuplicateAlternateLabels>()
      fail()
    } catch (e: IllegalStateException) {
      assertThat(e).hasMessageThat().contains("Duplicate alternate label")
    }
  }

  @JsonClass(generateAdapter = false, generator = "sealed:type")
  sealed class DuplicateAlternateLabels {
    @TypeLabel("a", alternateLabels = ["aa"]) class TypeA : DuplicateAlternateLabels()

    @TypeLabel("b", alternateLabels = ["aa"]) class TypeB : DuplicateAlternateLabels()
  }

  @Test
  fun genericSubtypes() {
    try {
      moshi.adapter<GenericSubtypes<String>>()
      fail()
    } catch (e: IllegalStateException) {
      assertThat(e)
        .hasMessageThat()
        .contains(
          "Moshi-sealed subtypes cannot be generic: class dev.zacsweers.moshix.sealed.sample.test.ReflectOnlyTests\$GenericSubtypes\$TypeB"
        )
    }
  }

  @JsonClass(generateAdapter = false, generator = "sealed:type")
  sealed class GenericSubtypes<T> {
    // This form is ok
    @TypeLabel("a") class TypeA : GenericSubtypes<String>()

    // This form is not ok
    @TypeLabel("b") class TypeB<T> : GenericSubtypes<T>()
  }

  @Test
  fun recursiveTypeWithObjectSubtype() {
    val adapter = moshi.adapter<Node>()
    val value = Node.Pointer(Node.Pointer(Node.Empty))
    val json = """{"type":"pointer","target":{"type":"pointer","target":{"type":"empty"}}}"""

    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
  }

  @JsonClass(generateAdapter = false, generator = "sealed:type")
  sealed interface Node {
    @TypeLabel("pointer") data class Pointer(val target: Node) : Node

    @TypeLabel("empty") data object Empty : Node
  }

  @Test
  fun mutuallyRecursiveTypesWithObjectSubtypes() {
    val adapter = moshi.adapter<Left>()
    val value = Left.ToRight(Right.ToLeft(Left.ToRight(Right.End)))
    val json =
      """{"type":"right","right":{"kind":"left","left":{"type":"right","right":{"kind":"end"}}}}"""

    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
  }

  @JsonClass(generateAdapter = false, generator = "sealed:type")
  sealed interface Left {
    @TypeLabel("right") data class ToRight(val right: Right) : Left

    @TypeLabel("end") data object End : Left
  }

  @JsonClass(generateAdapter = false, generator = "sealed:kind")
  sealed interface Right {
    @TypeLabel("left") data class ToLeft(val left: Left) : Right

    @TypeLabel("end") data object End : Right
  }

  /** A factory ahead of the sealed factory must apply once per nested value. */
  @Test
  fun recursiveTypeWithWrappingFactory() {
    val wrappingFactory =
      object : JsonAdapter.Factory {
        override fun create(
          type: java.lang.reflect.Type,
          annotations: Set<Annotation>,
          moshi: Moshi,
        ): JsonAdapter<*>? {
          if (type != Node::class.java) {
            return null
          }
          val delegate = moshi.nextAdapter<Node>(this, type, annotations)
          return object : JsonAdapter<Node>() {
            override fun fromJson(reader: JsonReader): Node? {
              reader.beginArray()
              return delegate.fromJson(reader).also { reader.endArray() }
            }

            override fun toJson(writer: JsonWriter, value: Node?) {
              writer.beginArray()
              delegate.toJson(writer, value)
              writer.endArray()
            }
          }
        }
      }
    val adapter =
      Moshi.Builder()
        .add(wrappingFactory)
        .add(type.newSealedFactory())
        .addLast(KotlinJsonAdapterFactory())
        .build()
        .adapter<Node>()
    val value = Node.Pointer(Node.Pointer(Node.Empty))
    val json = """[{"type":"pointer","target":[{"type":"pointer","target":[{"type":"empty"}]}]}]"""

    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
  }
}
