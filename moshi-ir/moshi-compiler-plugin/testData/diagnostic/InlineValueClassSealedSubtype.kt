// RENDER_DIAGNOSTICS_FULL_TEXT

package test

import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonQualifier
import dev.zacsweers.moshix.sealed.annotations.TypeLabel

@JsonClass(generateAdapter = true, generator = "sealed:type")
sealed interface BaseType {
  @TypeLabel("a")
  @JsonClass(generateAdapter = true)
  class TypeA(val value: Int) : BaseType

  <!MOSHI_ERROR!>@TypeLabel("b")
  @JvmInline
  @JsonClass(generateAdapter = true)
  value class TypeB(val value: Int) : BaseType<!>

  // With no value to write, a class whose only property is ignored keeps the object form.
  @TypeLabel("c")
  @JvmInline
  @JsonClass(generateAdapter = true)
  value class TypeC(@Transient val value: Int = 0) : BaseType

  // The label goes in the JSON object of the underlying value.
  @TypeLabel("data")
  @JvmInline
  @JsonClass(generateAdapter = true)
  value class OfData(val value: Data) : BaseType

  @TypeLabel("dataBox")
  @JvmInline
  @JsonClass(generateAdapter = true)
  value class OfDataBox(val value: DataBox) : BaseType

  // A sealed type with another label key can share the object.
  @TypeLabel("otherKey")
  @JvmInline
  @JsonClass(generateAdapter = true)
  value class OfOtherKey(val value: OtherKey) : BaseType

  // A qualified property has a custom adapter, which can write an object.
  @TypeLabel("qualified")
  @JvmInline
  @JsonClass(generateAdapter = true)
  value class OfQualified(@Custom val value: Int) : BaseType

  <!MOSHI_ERROR!>@TypeLabel("string")
  @JvmInline
  @JsonClass(generateAdapter = true)
  value class OfString(val value: String) : BaseType<!>

  <!MOSHI_ERROR!>@TypeLabel("list")
  @JvmInline
  @JsonClass(generateAdapter = true)
  value class OfList(val value: List<Data>) : BaseType<!>

  <!MOSHI_ERROR!>@TypeLabel("enum")
  @JvmInline
  @JsonClass(generateAdapter = true)
  value class OfEnum(val value: Size) : BaseType<!>

  <!MOSHI_ERROR!>@TypeLabel("intBox")
  @JvmInline
  @JsonClass(generateAdapter = true)
  value class OfIntBox(val value: IntBox) : BaseType<!>

  <!MOSHI_ERROR!>@TypeLabel("map")
  @JvmInline
  @JsonClass(generateAdapter = true)
  value class OfMap(val value: Map<String, Int>) : BaseType<!>

  <!MOSHI_ERROR!>@TypeLabel("nullable")
  @JvmInline
  @JsonClass(generateAdapter = true)
  value class OfNullable(val value: Data?) : BaseType<!>

  <!MOSHI_ERROR!>@TypeLabel("sealed")
  @JvmInline
  @JsonClass(generateAdapter = true)
  value class OfSealed(val value: BaseType) : BaseType<!>
}

@JsonClass(generateAdapter = true) class Data(val value: Int)

@JvmInline @JsonClass(generateAdapter = true) value class DataBox(val value: Data)

@JvmInline @JsonClass(generateAdapter = true) value class IntBox(val value: Int)

enum class Size {
  SMALL
}

@JsonQualifier annotation class Custom

@JsonClass(generateAdapter = true, generator = "sealed:kind")
sealed interface OtherKey {
  @TypeLabel("a") @JsonClass(generateAdapter = true) class A(val value: Int) : OtherKey
}
