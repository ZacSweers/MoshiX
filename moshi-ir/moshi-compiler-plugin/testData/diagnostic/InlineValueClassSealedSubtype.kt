// RENDER_DIAGNOSTICS_FULL_TEXT

package test

import com.squareup.moshi.JsonClass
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
}
