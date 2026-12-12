// RENDER_DIAGNOSTICS_FULL_TEXT

package test

import com.squareup.moshi.JsonClass
import dev.zacsweers.moshix.sealed.annotations.TypeLabel

@JsonClass(generateAdapter = true, generator = "sealed:type")
sealed interface BaseType {
  @TypeLabel("a")
  class TypeA : BaseType

  <!MOSHI_ERROR!>@TypeLabel("b")
  @JvmInline
  value class TypeB(val value: Int) : BaseType<!>
}
