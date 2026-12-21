// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.reflect

import com.google.common.truth.Truth.assertThat
import com.squareup.moshi.FromJson
import com.squareup.moshi.Json
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonQualifier
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import com.squareup.moshi.ToJson
import com.squareup.moshi.Types
import com.squareup.moshi.adapter
import java.io.ByteArrayOutputStream
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.lang.reflect.WildcardType
import java.util.Locale
import java.util.SimpleTimeZone
import kotlin.annotation.AnnotationRetention.RUNTIME
import kotlin.jvm.internal.DefaultConstructorMarker
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import org.assertj.core.api.Assertions
import org.junit.Assert.fail
import org.junit.Ignore
import org.junit.Test

@Suppress("UNUSED", "UNUSED_PARAMETER")
class KotlinJsonAdapterTest {
  @Test
  fun constructorParameters() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<ConstructorParameters>()

    val encoded = ConstructorParameters(3, 5)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"a":3,"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"b":6}""")!!
    assertThat(decoded.a).isEqualTo(4)
    assertThat(decoded.b).isEqualTo(6)
  }

  class ConstructorParameters(var a: Int, var b: Int)

  @Test
  fun properties() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<Properties>()

    val encoded = Properties()
    encoded.a = 3
    encoded.b = 5
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"a":3,"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":3,"b":5}""")!!
    assertThat(decoded.a).isEqualTo(3)
    assertThat(decoded.b).isEqualTo(5)
  }

  class Properties {
    var a: Int = -1
    var b: Int = -1
  }

  @Test
  fun constructorParametersAndProperties() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<ConstructorParametersAndProperties>()

    val encoded = ConstructorParametersAndProperties(3)
    encoded.b = 5
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"a":3,"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"b":6}""")!!
    assertThat(decoded.a).isEqualTo(4)
    assertThat(decoded.b).isEqualTo(6)
  }

  class ConstructorParametersAndProperties(var a: Int) {
    var b: Int = -1
  }

  @Test
  fun immutableConstructorParameters() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<ImmutableConstructorParameters>()

    val encoded = ImmutableConstructorParameters(3, 5)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"a":3,"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"b":6}""")!!
    assertThat(decoded.a).isEqualTo(4)
    assertThat(decoded.b).isEqualTo(6)
  }

  class ImmutableConstructorParameters(val a: Int, val b: Int)

  @Test
  fun immutableProperties() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<ImmutableProperties>()

    val encoded = ImmutableProperties(3, 5)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"a":3,"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":3,"b":5}""")!!
    assertThat(decoded.a).isEqualTo(3)
    assertThat(decoded.b).isEqualTo(5)
  }

  @Suppress("CanBePrimaryConstructorProperty")
  class ImmutableProperties(a: Int, b: Int) {
    val a = a
    val b = b
  }

  @Test
  fun constructorDefaults() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<ConstructorDefaultValues>()

    val encoded = ConstructorDefaultValues(3, 5)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"a":3,"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"b":6}""")!!
    assertThat(decoded.a).isEqualTo(-1)
    assertThat(decoded.b).isEqualTo(6)
  }

  class ConstructorDefaultValues(var a: Int = -1, var b: Int = -2)

  @Test
  fun duplicatedValueParameter() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<DuplicateValueParameter>()

    try {
      jsonAdapter.fromJson("""{"a":4,"a":4}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().contains("Multiple values for 'a' at $.a")
    }
  }

  class DuplicateValueParameter(var a: Int = -1, var b: Int = -2)

  @Test
  fun duplicatedValueProperty() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<DuplicateValueProperty>()

    try {
      jsonAdapter.fromJson("""{"a":4,"a":4}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().contains("Multiple values for 'a' at $.a")
    }
  }

  class DuplicateValueProperty {
    var a: Int = -1
    var b: Int = -2
  }

  @Test
  fun explicitNull() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<ExplicitNull>()

    val encoded = ExplicitNull(null, 5)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"b":5}""")
    assertThat(jsonAdapter.serializeNulls().toJson(encoded)).isEqualTo("""{"a":null,"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":null,"b":6}""")!!
    assertThat(decoded.a).isEqualTo(null)
    assertThat(decoded.b).isEqualTo(6)
  }

  class ExplicitNull(var a: Int?, var b: Int?)

  @Test
  fun absentNull() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<AbsentNull>()

    val encoded = AbsentNull(null, 5)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"b":5}""")
    assertThat(jsonAdapter.serializeNulls().toJson(encoded)).isEqualTo("""{"a":null,"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"b":6}""")!!
    assertThat(decoded.a).isNull()
    assertThat(decoded.b).isEqualTo(6)
  }

  class AbsentNull(var a: Int?, var b: Int?)

  @Test
  fun repeatedValue() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<RepeatedValue>()

    try {
      jsonAdapter.fromJson("""{"a":4,"b":null,"b":6}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().contains("Multiple values for 'b' at $.b")
    }
  }

  class RepeatedValue(var a: Int, var b: Int?)

  @Test
  fun constructorParameterWithQualifier() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).add(UppercaseJsonAdapter()).build()
    val jsonAdapter = moshi.adapter<ConstructorParameterWithQualifier>()

    val encoded = ConstructorParameterWithQualifier("Android", "Banana")
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"a":"ANDROID","b":"Banana"}""")

    val decoded = jsonAdapter.fromJson("""{"a":"Android","b":"Banana"}""")!!
    assertThat(decoded.a).isEqualTo("android")
    assertThat(decoded.b).isEqualTo("Banana")
  }

  class ConstructorParameterWithQualifier(@Uppercase var a: String, var b: String)

  @Test
  fun propertyWithQualifier() {
    val moshi =
      Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).add(UppercaseJsonAdapter()).build()
    val jsonAdapter = moshi.adapter<PropertyWithQualifier>()

    val encoded = PropertyWithQualifier()
    encoded.a = "Android"
    encoded.b = "Banana"
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"a":"ANDROID","b":"Banana"}""")

    val decoded = jsonAdapter.fromJson("""{"a":"Android","b":"Banana"}""")!!
    assertThat(decoded.a).isEqualTo("android")
    assertThat(decoded.b).isEqualTo("Banana")
  }

  class PropertyWithQualifier {
    @Uppercase var a: String = ""
    var b: String = ""
  }

  @Test
  fun constructorParameterWithJsonName() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<ConstructorParameterWithJsonName>()

    val encoded = ConstructorParameterWithJsonName(3, 5)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"key a":3,"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"key a":4,"b":6}""")!!
    assertThat(decoded.a).isEqualTo(4)
    assertThat(decoded.b).isEqualTo(6)
  }

  class ConstructorParameterWithJsonName(@Json(name = "key a") var a: Int, var b: Int)

  @Test
  fun propertyWithJsonName() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<PropertyWithJsonName>()

    val encoded = PropertyWithJsonName()
    encoded.a = 3
    encoded.b = 5
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"key a":3,"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"key a":4,"b":6}""")!!
    assertThat(decoded.a).isEqualTo(4)
    assertThat(decoded.b).isEqualTo(6)
  }

  class PropertyWithJsonName {
    @Json(name = "key a") var a: Int = -1
    var b: Int = -1
  }

  @Test
  fun transientConstructorParameter() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<TransientConstructorParameter>()

    val encoded = TransientConstructorParameter(3, 5)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"b":6}""")!!
    assertThat(decoded.a).isEqualTo(-1)
    assertThat(decoded.b).isEqualTo(6)
  }

  class TransientConstructorParameter(@Transient var a: Int = -1, var b: Int = -1)

  @Test
  fun multipleTransientConstructorParameters() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter(MultipleTransientConstructorParameters::class.java)

    val encoded = MultipleTransientConstructorParameters(3, 5, 7)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"b":6}""")!!
    assertThat(decoded.a).isEqualTo(-1)
    assertThat(decoded.b).isEqualTo(6)
    assertThat(decoded.c).isEqualTo(-1)
  }

  class MultipleTransientConstructorParameters(
    @Transient var a: Int = -1,
    var b: Int = -1,
    @Transient var c: Int = -1,
  )

  @Test
  fun requiredTransientConstructorParameterFails() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    try {
      moshi.adapter<RequiredTransientConstructorParameter>()
      fail()
    } catch (expected: IllegalArgumentException) {
      assertThat(expected)
        .hasMessageThat()
        .contains(
          "No default value for transient/ignored constructor parameter 'a' on type '${RequiredTransientConstructorParameter::class.qualifiedName}'"
        )
    }
  }

  class RequiredTransientConstructorParameter(@Transient var a: Int)

  @Test
  fun requiredIgnoredConstructorParameterFails() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    try {
      moshi.adapter<RequiredIgnoredConstructorParameter>()
      fail()
    } catch (expected: IllegalArgumentException) {
      assertThat(expected)
        .hasMessageThat()
        .contains(
          "No default value for transient/ignored constructor parameter 'a' on type '${RequiredIgnoredConstructorParameter::class.qualifiedName}'"
        )
    }
  }

  class RequiredIgnoredConstructorParameter(@Json(ignore = true) var a: Int)

  @Test
  fun transientProperty() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<TransientProperty>()

    val encoded = TransientProperty()
    encoded.a = 3
    encoded.setB(4)
    encoded.c = 5
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"c":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"b":5,"c":6}""")!!
    assertThat(decoded.a).isEqualTo(-1)
    assertThat(decoded.getB()).isEqualTo(-1)
    assertThat(decoded.c).isEqualTo(6)
  }

  class TransientProperty {
    @Transient var a: Int = -1
    @Transient private var b: Int = -1
    var c: Int = -1

    fun getB() = b

    fun setB(b: Int) {
      this.b = b
    }
  }

  @Test
  fun constructorParametersAndPropertiesWithSameNamesMustHaveSameTypes() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    try {
      moshi.adapter<ConstructorParameterWithSameNameAsPropertyButDifferentType>()
      fail()
    } catch (expected: IllegalArgumentException) {
      assertThat(expected)
        .hasMessageThat()
        .contains(
          "'a' has a constructor parameter of type " +
            "kotlin.Int but a property of type kotlin.String."
        )
    }
  }

  class ConstructorParameterWithSameNameAsPropertyButDifferentType(a: Int) {
    var a = "boo"
  }

  @Test
  fun supertypeConstructorParameters() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<SubtypeConstructorParameters>()

    val encoded = SubtypeConstructorParameters(3, 5)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"a":3,"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"b":6}""")!!
    assertThat(decoded.a).isEqualTo(4)
    assertThat(decoded.b).isEqualTo(6)
  }

  open class SupertypeConstructorParameters(var a: Int)

  class SubtypeConstructorParameters(a: Int, var b: Int) : SupertypeConstructorParameters(a)

  @Test
  fun supertypeProperties() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<SubtypeProperties>()

    val encoded = SubtypeProperties()
    encoded.a = 3
    encoded.b = 5
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"b":5,"a":3}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"b":6}""")!!
    assertThat(decoded.a).isEqualTo(4)
    assertThat(decoded.b).isEqualTo(6)
  }

  open class SupertypeProperties {
    var a: Int = -1
  }

  class SubtypeProperties : SupertypeProperties() {
    var b: Int = -1
  }

  @Test
  fun extendsPlatformClassWithPrivateField() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<ExtendsPlatformClassWithPrivateField>()

    val encoded = ExtendsPlatformClassWithPrivateField(3)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"a":3}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"id":"B"}""")!!
    assertThat(decoded.a).isEqualTo(4)
    assertThat(decoded.id).isEqualTo("C")
  }

  internal class ExtendsPlatformClassWithPrivateField(var a: Int) : SimpleTimeZone(0, "C")

  @Ignore("Pending review")
  @Test
  fun extendsPlatformClassWithProtectedField() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<ExtendsPlatformClassWithProtectedField>()

    val encoded = ExtendsPlatformClassWithProtectedField(3)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"a":3,"buf":[0,0],"count":0}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"buf":[0,0],"size":0}""")!!
    assertThat(decoded.a).isEqualTo(4)
    assertThat(decoded.buf()).isEqualTo(ByteArray(2, { 0 }))
    assertThat(decoded.count()).isEqualTo(0)
  }

  internal class ExtendsPlatformClassWithProtectedField(var a: Int) : ByteArrayOutputStream(2) {
    fun buf() = buf

    fun count() = count
  }

  @Test
  fun platformTypeThrows() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    try {
      moshi.adapter<Triple<*, *, *>>()
      fail()
    } catch (e: IllegalArgumentException) {
      assertThat(e)
        .hasMessageThat()
        .contains(
          "Platform class kotlin.Triple in kotlin.Triple<?, ?, ?> requires explicit JsonAdapter to be registered"
        )
    }
  }

  @Test
  fun privateConstructorParameters() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<PrivateConstructorParameters>()

    val encoded = PrivateConstructorParameters(3, 5)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"a":3,"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"b":6}""")!!
    assertThat(decoded.a()).isEqualTo(4)
    assertThat(decoded.b()).isEqualTo(6)
  }

  class PrivateConstructorParameters(private var a: Int, private var b: Int) {
    fun a() = a

    fun b() = b
  }

  @Test
  fun privateConstructor() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<PrivateConstructor>()

    val encoded = PrivateConstructor.newInstance(3, 5)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"a":3,"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"b":6}""")!!
    assertThat(decoded.a()).isEqualTo(4)
    assertThat(decoded.b()).isEqualTo(6)
  }

  class PrivateConstructor private constructor(var a: Int, var b: Int) {
    fun a() = a

    fun b() = b

    companion object {
      fun newInstance(a: Int, b: Int) = PrivateConstructor(a, b)
    }
  }

  @Test
  fun privateProperties() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<PrivateProperties>()

    val encoded = PrivateProperties()
    encoded.a(3)
    encoded.b(5)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"a":3,"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"b":6}""")!!
    assertThat(decoded.a()).isEqualTo(4)
    assertThat(decoded.b()).isEqualTo(6)
  }

  class PrivateProperties {
    private var a: Int = -1
    private var b: Int = -1

    fun a() = a

    fun a(a: Int) {
      this.a = a
    }

    fun b() = b

    fun b(b: Int) {
      this.b = b
    }
  }

  @Test
  fun unsettablePropertyIgnored() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<UnsettableProperty>()

    val encoded = UnsettableProperty()
    encoded.b = 5
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"b":6}""")!!
    assertThat(decoded.a).isEqualTo(-1)
    assertThat(decoded.b).isEqualTo(6)
  }

  class UnsettableProperty {
    val a: Int = -1
    var b: Int = -1
  }

  @Test
  fun getterOnlyNoBackingField() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<GetterOnly>()

    val encoded = GetterOnly(3, 5)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"a":3,"b":5}""")

    val decoded = jsonAdapter.fromJson("""{"a":4,"b":6}""")!!
    assertThat(decoded.a).isEqualTo(4)
    assertThat(decoded.b).isEqualTo(6)
    assertThat(decoded.total).isEqualTo(10)
  }

  class GetterOnly(var a: Int, var b: Int) {
    val total: Int
      get() = a + b
  }

  @Test
  fun getterAndSetterNoBackingField() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<GetterAndSetter>()

    val encoded = GetterAndSetter(3, 5)
    assertThat(jsonAdapter.toJson(encoded)).isEqualTo("""{"a":3,"b":5,"total":8}""")

    // Whether b is 6 or 7 is an implementation detail. Currently we call constructors then setters.
    val decoded1 = jsonAdapter.fromJson("""{"a":4,"b":6,"total":11}""")!!
    assertThat(decoded1.a).isEqualTo(4)
    assertThat(decoded1.b).isEqualTo(7)
    assertThat(decoded1.total).isEqualTo(11)

    // Whether b is 6 or 7 is an implementation detail. Currently we call constructors then setters.
    val decoded2 = jsonAdapter.fromJson("""{"a":4,"total":11,"b":6}""")!!
    assertThat(decoded2.a).isEqualTo(4)
    assertThat(decoded2.b).isEqualTo(7)
    assertThat(decoded2.total).isEqualTo(11)
  }

  class GetterAndSetter(var a: Int, var b: Int) {
    var total: Int
      get() = a + b
      set(value) {
        b = value - a
      }
  }

  @Test
  fun nonPropertyConstructorParameter() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    try {
      moshi.adapter<NonPropertyConstructorParameter>()
      fail()
    } catch (expected: IllegalArgumentException) {
      assertThat(expected)
        .hasMessageThat()
        .contains(
          "No property for required constructor parameter 'a' on type '${NonPropertyConstructorParameter::class.qualifiedName}'"
        )
    }
  }

  class NonPropertyConstructorParameter(a: Int, val b: Int)

  @Test
  fun kotlinEnumsAreNotCovered() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<UsingEnum>()

    assertThat(adapter.fromJson("""{"e": "A"}""")).isEqualTo(UsingEnum(KotlinEnum.A))
  }

  data class UsingEnum(val e: KotlinEnum)

  enum class KotlinEnum {
    A,
    B,
  }

  @Test
  fun interfacesNotSupported() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    try {
      moshi.adapter<Interface>()
      fail()
    } catch (e: IllegalArgumentException) {
      assertThat(e)
        .hasMessageThat()
        .contains(
          "No JsonAdapter for interface " +
            "dev.zacsweers.moshix.reflect.KotlinJsonAdapterTest\$Interface (with no annotations)"
        )
    }
  }

  interface Interface

  @Test
  fun abstractClassesNotSupported() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    try {
      moshi.adapter<AbstractClass>()
      fail()
    } catch (e: IllegalArgumentException) {
      assertThat(e)
        .hasMessageThat()
        .contains(
          "Cannot serialize abstract class " +
            "dev.zacsweers.moshix.reflect.KotlinJsonAdapterTest\$AbstractClass"
        )
    }
  }

  abstract class AbstractClass(val a: Int)

  @Test
  fun innerClassesNotSupported() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    try {
      moshi.adapter<InnerClass>()
      fail()
    } catch (e: IllegalArgumentException) {
      assertThat(e)
        .hasMessageThat()
        .contains(
          "Cannot serialize inner class " +
            "dev.zacsweers.moshix.reflect.KotlinJsonAdapterTest\$InnerClass"
        )
    }
  }

  inner class InnerClass(val a: Int)

  @Test
  fun localClassesNotSupported() {
    class LocalClass(val a: Int)
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    try {
      moshi.adapter<LocalClass>()
      fail()
    } catch (e: IllegalArgumentException) {
      assertThat(e)
        .hasMessageThat()
        .contains(
          "Cannot serialize local class or object expression " +
            "dev.zacsweers.moshix.reflect.KotlinJsonAdapterTest\$localClassesNotSupported\$LocalClass"
        )
    }
  }

  @Test
  fun objectDeclarationsNotSupported() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    try {
      moshi.adapter<ObjectDeclaration>()
      fail()
    } catch (e: IllegalArgumentException) {
      assertThat(e)
        .hasMessageThat()
        .contains(
          "Cannot serialize object declaration " +
            "dev.zacsweers.moshix.reflect.KotlinJsonAdapterTest\$ObjectDeclaration"
        )
    }
  }

  object ObjectDeclaration {
    var a = 5
  }

  @Test
  fun anonymousClassesNotSupported() {
    val expression =
      object : Any() {
        var a = 5
      }
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    try {
      moshi.adapter(expression.javaClass)
      fail()
    } catch (e: IllegalArgumentException) {
      // anonymous/local classes are slightly different in bytecode across JVM versions
      assertThat(e)
        .hasMessageThat()
        .contains(
          "Cannot serialize anonymous class " +
            "dev.zacsweers.moshix.reflect.KotlinJsonAdapterTest\$anonymousClassesNotSupported" +
            "\$expression$1"
        )
    }
  }

  @Test
  fun manyProperties32() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<ManyProperties32>()

    val encoded =
      ManyProperties32(
        101,
        102,
        103,
        104,
        105,
        106,
        107,
        108,
        109,
        110,
        111,
        112,
        113,
        114,
        115,
        116,
        117,
        118,
        119,
        120,
        121,
        122,
        123,
        124,
        125,
        126,
        127,
        128,
        129,
        130,
        131,
        132,
      )
    val json =
      ("""
        |{
        |"v01":101,"v02":102,"v03":103,"v04":104,"v05":105,
        |"v06":106,"v07":107,"v08":108,"v09":109,"v10":110,
        |"v11":111,"v12":112,"v13":113,"v14":114,"v15":115,
        |"v16":116,"v17":117,"v18":118,"v19":119,"v20":120,
        |"v21":121,"v22":122,"v23":123,"v24":124,"v25":125,
        |"v26":126,"v27":127,"v28":128,"v29":129,"v30":130,
        |"v31":131,"v32":132
        |}
        |""")
        .trimMargin()
        .replace("\n", "")

    assertThat(jsonAdapter.toJson(encoded)).isEqualTo(json)

    val decoded = jsonAdapter.fromJson(json)!!
    assertThat(decoded.v01).isEqualTo(101)
    assertThat(decoded.v32).isEqualTo(132)
  }

  class ManyProperties32(
    var v01: Int,
    var v02: Int,
    var v03: Int,
    var v04: Int,
    var v05: Int,
    var v06: Int,
    var v07: Int,
    var v08: Int,
    var v09: Int,
    var v10: Int,
    var v11: Int,
    var v12: Int,
    var v13: Int,
    var v14: Int,
    var v15: Int,
    var v16: Int,
    var v17: Int,
    var v18: Int,
    var v19: Int,
    var v20: Int,
    var v21: Int,
    var v22: Int,
    var v23: Int,
    var v24: Int,
    var v25: Int,
    var v26: Int,
    var v27: Int,
    var v28: Int,
    var v29: Int,
    var v30: Int,
    var v31: Int,
    var v32: Int,
  )

  @Test
  fun manyProperties33() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val jsonAdapter = moshi.adapter<ManyProperties33>()

    val encoded =
      ManyProperties33(
        101,
        102,
        103,
        104,
        105,
        106,
        107,
        108,
        109,
        110,
        111,
        112,
        113,
        114,
        115,
        116,
        117,
        118,
        119,
        120,
        121,
        122,
        123,
        124,
        125,
        126,
        127,
        128,
        129,
        130,
        131,
        132,
        133,
      )
    val json =
      ("""
        |{
        |"v01":101,"v02":102,"v03":103,"v04":104,"v05":105,
        |"v06":106,"v07":107,"v08":108,"v09":109,"v10":110,
        |"v11":111,"v12":112,"v13":113,"v14":114,"v15":115,
        |"v16":116,"v17":117,"v18":118,"v19":119,"v20":120,
        |"v21":121,"v22":122,"v23":123,"v24":124,"v25":125,
        |"v26":126,"v27":127,"v28":128,"v29":129,"v30":130,
        |"v31":131,"v32":132,"v33":133
        |}
        |""")
        .trimMargin()
        .replace("\n", "")

    assertThat(jsonAdapter.toJson(encoded)).isEqualTo(json)

    val decoded = jsonAdapter.fromJson(json)!!
    assertThat(decoded.v01).isEqualTo(101)
    assertThat(decoded.v32).isEqualTo(132)
    assertThat(decoded.v33).isEqualTo(133)
  }

  class ManyProperties33(
    var v01: Int,
    var v02: Int,
    var v03: Int,
    var v04: Int,
    var v05: Int,
    var v06: Int,
    var v07: Int,
    var v08: Int,
    var v09: Int,
    var v10: Int,
    var v11: Int,
    var v12: Int,
    var v13: Int,
    var v14: Int,
    var v15: Int,
    var v16: Int,
    var v17: Int,
    var v18: Int,
    var v19: Int,
    var v20: Int,
    var v21: Int,
    var v22: Int,
    var v23: Int,
    var v24: Int,
    var v25: Int,
    var v26: Int,
    var v27: Int,
    var v28: Int,
    var v29: Int,
    var v30: Int,
    var v31: Int,
    var v32: Int,
    var v33: Int,
  )

  data class Box<out T>(val data: T)

  @Test
  fun genericTypes() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val stringBoxAdapter =
      moshi.adapter<Box<String>>(
        Types.newParameterizedTypeWithOwner(
          KotlinJsonAdapterTest::class.java,
          Box::class.java,
          String::class.java,
        )
      )
    assertThat(stringBoxAdapter.fromJson("""{"data":"hello"}""")).isEqualTo(Box("hello"))
    assertThat(stringBoxAdapter.toJson(Box("hello"))).isEqualTo("""{"data":"hello"}""")
  }

  data class NestedGenerics<R, C, out V>(val value: Map<R, Map<C, List<V>>>)

  @Test
  fun nestedGenericTypes() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val type =
      Types.newParameterizedTypeWithOwner(
        KotlinJsonAdapterTest::class.java,
        NestedGenerics::class.java,
        String::class.java,
        Int::class.javaObjectType,
        Types.newParameterizedTypeWithOwner(
          KotlinJsonAdapterTest::class.java,
          Box::class.java,
          String::class.java,
        ),
      )
    val adapter = moshi.adapter<NestedGenerics<String, Int, Box<String>>>(type).indent("  ")
    val json =
      """
      |{
      |  "value": {
      |    "hello": {
      |      "1": [
      |        {
      |          "data": " "
      |        },
      |        {
      |          "data": "world!"
      |        }
      |      ]
      |    }
      |  }
      |}
      """
        .trimMargin()
    val value = NestedGenerics(mapOf("hello" to mapOf(1 to listOf(Box(" "), Box("world!")))))
    assertThat(adapter.fromJson(json)).isEqualTo(value)
    assertThat(adapter.toJson(value)).isEqualTo(json)
  }

  @Test
  fun mixingReflectionAndCodegen() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val generatedAdapter = moshi.adapter<UsesGeneratedAdapter>()
    val reflectionAdapter = moshi.adapter<UsesReflectionAdapter>()

    assertThat(generatedAdapter.toString())
      .isEqualTo("GeneratedJsonAdapter(KotlinJsonAdapterTest.UsesGeneratedAdapter).nullSafe()")
    assertThat(reflectionAdapter.toString())
      .isEqualTo(
        "KotlinJsonAdapter(dev.zacsweers.moshix.reflect.KotlinJsonAdapterTest" +
          ".UsesReflectionAdapter).nullSafe()"
      )
  }

  @JsonClass(generateAdapter = true) class UsesGeneratedAdapter(var a: Int, var b: Int)

  @JsonClass(generateAdapter = false) class UsesReflectionAdapter(var a: Int, var b: Int)

  @Retention(RUNTIME) @JsonQualifier annotation class Uppercase

  class UppercaseJsonAdapter {
    @ToJson
    fun toJson(@Uppercase s: String): String {
      return s.uppercase(Locale.US)
    }

    @FromJson
    @Uppercase
    fun fromJson(s: String): String {
      return s.lowercase(Locale.US)
    }
  }

  data class HasNullableBoolean(val boolean: Boolean?)

  @Test
  fun nullablePrimitivesUseBoxedPrimitiveAdapters() {
    val moshi =
      Moshi.Builder()
        .add(
          JsonAdapter.Factory { type, _, _ ->
            if (Boolean::class.javaObjectType == type) {
              return@Factory object : JsonAdapter<Boolean?>() {
                override fun fromJson(reader: JsonReader): Boolean? {
                  if (reader.peek() != JsonReader.Token.BOOLEAN) {
                    reader.skipValue()
                    return null
                  }
                  return reader.nextBoolean()
                }

                override fun toJson(writer: JsonWriter, value: Boolean?) {
                  writer.value(value)
                }
              }
            }
            null
          }
        )
        .add(MetadataKotlinJsonAdapterFactory())
        .build()
    val adapter = moshi.adapter<HasNullableBoolean>().serializeNulls()
    assertThat(adapter.fromJson("""{"boolean":"not a boolean"}"""))
      .isEqualTo(HasNullableBoolean(null))
    assertThat(adapter.toJson(HasNullableBoolean(null))).isEqualTo("""{"boolean":null}""")
  }

  @Test
  fun adaptersAreNullSafe() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()

    // TODO in CR: We had to mark this as nullable, vs before the jsonadapter factory would always
    // run
    val adapter = moshi.adapter<HasNullableBoolean?>()
    assertThat(adapter.fromJson("null")).isNull()
    assertThat(adapter.toJson(null)).isEqualTo("null")
  }

  @Test
  fun kotlinClassesWithoutAdapterAreRefused() {
    val moshi = Moshi.Builder().build()
    try {
      moshi.adapter<PlainKotlinClass>()
      fail("Should not pass here")
    } catch (e: IllegalArgumentException) {
      assertThat(e).hasMessageThat().contains("Reflective serialization of Kotlin classes")
    }
  }

  class PlainKotlinClass

  @Test
  fun mapOfStringToStandardReflectionWildcards() {
    mapWildcardsParameterizedTest(
      MapOfStringToStandardReflection::class.java,
      """{"map":{"key":"value"}}""",
      MapOfStringToStandardReflection(mapOf("key" to "value")),
    )
  }

  @JvmSuppressWildcards(suppress = false)
  data class MapOfStringToStandardReflection(val map: Map<String, String> = mapOf())

  @Test
  fun mapOfStringToStandardCodegenWildcards() {
    mapWildcardsParameterizedTest(
      MapOfStringToStandardCodegen::class.java,
      """{"map":{"key":"value"}}""",
      MapOfStringToStandardCodegen(mapOf("key" to "value")),
    )
  }

  @JsonClass(generateAdapter = true)
  @JvmSuppressWildcards(suppress = false)
  data class MapOfStringToStandardCodegen(val map: Map<String, String> = mapOf())

  @Test
  fun mapOfStringToEnumReflectionWildcards() {
    mapWildcardsParameterizedTest(
      MapOfStringToEnumReflection::class.java,
      """{"map":{"key":"A"}}""",
      MapOfStringToEnumReflection(mapOf("key" to KotlinEnum.A)),
    )
  }

  @JvmSuppressWildcards(suppress = false)
  data class MapOfStringToEnumReflection(val map: Map<String, KotlinEnum> = mapOf())

  @Test
  fun mapOfStringToEnumCodegenWildcards() {
    mapWildcardsParameterizedTest(
      MapOfStringToEnumCodegen::class.java,
      """{"map":{"key":"A"}}""",
      MapOfStringToEnumCodegen(mapOf("key" to KotlinEnum.A)),
    )
  }

  @JsonClass(generateAdapter = true)
  @JvmSuppressWildcards(suppress = false)
  data class MapOfStringToEnumCodegen(val map: Map<String, KotlinEnum> = mapOf())

  @Test
  fun mapOfStringToCollectionReflectionWildcards() {
    mapWildcardsParameterizedTest(
      MapOfStringToCollectionReflection::class.java,
      """{"map":{"key":[]}}""",
      MapOfStringToCollectionReflection(mapOf("key" to listOf())),
    )
  }

  @JvmSuppressWildcards(suppress = false)
  data class MapOfStringToCollectionReflection(val map: Map<String, List<Int>> = mapOf())

  @Test
  fun mapOfStringToCollectionCodegenWildcards() {
    mapWildcardsParameterizedTest(
      MapOfStringToCollectionCodegen::class.java,
      """{"map":{"key":[]}}""",
      MapOfStringToCollectionCodegen(mapOf("key" to listOf())),
    )
  }

  @JsonClass(generateAdapter = true)
  @JvmSuppressWildcards(suppress = false)
  data class MapOfStringToCollectionCodegen(val map: Map<String, List<Int>> = mapOf())

  @Test
  fun mapOfStringToMapReflectionWildcards() {
    mapWildcardsParameterizedTest(
      MapOfStringToMapReflection::class.java,
      """{"map":{"key":{}}}""",
      MapOfStringToMapReflection(mapOf("key" to mapOf())),
    )
  }

  @JvmSuppressWildcards(suppress = false)
  data class MapOfStringToMapReflection(val map: Map<String, Map<String, Int>> = mapOf())

  @Test
  fun mapOfStringToMapCodegenWildcards() {
    mapWildcardsParameterizedTest(
      MapOfStringToMapCodegen::class.java,
      """{"map":{"key":{}}}""",
      MapOfStringToMapCodegen(mapOf("key" to mapOf())),
    )
  }

  @JsonClass(generateAdapter = true)
  @JvmSuppressWildcards(suppress = false)
  data class MapOfStringToMapCodegen(val map: Map<String, Map<String, Int>> = mapOf())

  @Test
  fun mapOfStringToArrayReflectionWildcards() {
    mapWildcardsParameterizedTest(
      MapOfStringToArrayReflection::class.java,
      """{"map":{"key":[]}}""",
      MapOfStringToArrayReflection(mapOf("key" to arrayOf())),
    )
  }

  @JvmSuppressWildcards(suppress = false)
  data class MapOfStringToArrayReflection(val map: Map<String, Array<Int>> = mapOf())

  @Test
  fun mapOfStringToArrayCodegenWildcards() {
    mapWildcardsParameterizedTest(
      MapOfStringToArrayCodegen::class.java,
      """{"map":{"key":[]}}""",
      MapOfStringToArrayCodegen(mapOf("key" to arrayOf())),
    )
  }

  @JsonClass(generateAdapter = true)
  @JvmSuppressWildcards(suppress = false)
  data class MapOfStringToArrayCodegen(val map: Map<String, Array<Int>> = mapOf())

  @Test
  fun mapOfStringToClassReflectionWildcards() {
    mapWildcardsParameterizedTest(
      MapOfStringToClassReflection::class.java,
      """{"map":{"key":{"a":19,"b":42}}}""",
      MapOfStringToClassReflection(mapOf("key" to ConstructorParameters(19, 42))),
    )
  }

  @JvmSuppressWildcards(suppress = false)
  data class MapOfStringToClassReflection(val map: Map<String, ConstructorParameters> = mapOf())

  @Test
  fun mapOfStringToClassCodegenWildcards() {
    mapWildcardsParameterizedTest(
      MapOfStringToClassCodegen::class.java,
      """{"map":{"key":{"a":19,"b":42}}}""",
      MapOfStringToClassCodegen(mapOf("key" to ConstructorParameters(19, 42))),
    )
  }

  @JsonClass(generateAdapter = true)
  @JvmSuppressWildcards(suppress = false)
  data class MapOfStringToClassCodegen(val map: Map<String, ConstructorParameters> = mapOf())

  @Test
  fun sealedClassesAreRejected() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()

    try {
      moshi.adapter<SealedClass>()
      fail()
    } catch (e: IllegalArgumentException) {
      assertThat(e).hasMessageThat().contains("Cannot reflectively serialize sealed class")
    }
  }

  sealed class SealedClass

  @Test
  fun inlineValueClassParameterWithDefaults() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<InlineValueClassWithDefaults>()

    val withDefault = adapter.fromJson("""{"inline":5}""")!!
    assertThat(withDefault.inline).isEqualTo(InlineValueClass(5))
    assertThat(withDefault.n).isEqualTo(1)

    val explicit = adapter.fromJson("""{"inline":5,"n":7}""")!!
    assertThat(explicit.inline).isEqualTo(InlineValueClass(5))
    assertThat(explicit.n).isEqualTo(7)

    val value = InlineValueClassWithDefaults(InlineValueClass(3), 4)
    val json = adapter.toJson(value)
    assertThat(json).isEqualTo("""{"inline":3,"n":4}""")
    assertThat(adapter.fromJson(json)).isEqualTo(value)
  }

  @JvmInline value class InlineValueClass(val i: Int = 0)

  data class InlineValueClassWithDefaults(val inline: InlineValueClass, val n: Int = 1)

  @Test
  fun inlineValueClass() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<TopLevelInlineValueClass>()

    // Written as the bare underlying value, like kotlinx.serialization.
    assertThat(adapter.toJson(TopLevelInlineValueClass(5))).isEqualTo("""5""")
    assertThat(adapter.fromJson("""6""")).isEqualTo(TopLevelInlineValueClass(6))
    assertThat(adapter.fromJson("""null""")).isNull()
  }

  @Test
  fun multiPropertyValueClass() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<MultiPropertyValueClass>()

    assertThat(adapter.toJson(MultiPropertyValueClass(1, "two", 3)))
      .isEqualTo("""{"a":1,"b":"two","c":3}""")
    assertThat(adapter.fromJson("""{"a":1,"b":"two","c":3}"""))
      .isEqualTo(MultiPropertyValueClass(1, "two", 3))
    assertThat(adapter.fromJson("""{"b":"two"}""")).isEqualTo(MultiPropertyValueClass(b = "two"))

    try {
      adapter.fromJson("""{"a":1}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().isEqualTo("Required value 'b' missing at $")
    }
  }

  @Test
  fun singlePropertyNonInlineValueClass() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<SinglePropertyValueClass>()

    assertThat(adapter.toJson(SinglePropertyValueClass(5))).isEqualTo("""{"i":5}""")
    assertThat(adapter.fromJson("""{"i":6}""")).isEqualTo(SinglePropertyValueClass(6))
    assertThat(adapter.fromJson("""{}""")).isEqualTo(SinglePropertyValueClass())
  }

  @Test
  fun valueClassWithDependentDefaults() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<ValueClassWithDependentDefaults>()

    assertThat(adapter.fromJson("""{"start":1}"""))
      .isEqualTo(ValueClassWithDependentDefaults(1, 2, "r1"))
    assertThat(adapter.fromJson("""{"start":1,"name":"x"}"""))
      .isEqualTo(ValueClassWithDependentDefaults(1, 2, "x"))
    assertThat(adapter.toJson(ValueClassWithDependentDefaults(1, 5, "x")))
      .isEqualTo("""{"start":1,"end":5,"name":"x"}""")
  }

  @Test
  fun valueClassWithTransientProperty() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<ValueClassWithTransient>()

    assertThat(adapter.toJson(ValueClassWithTransient(1, 2, 5)))
      .isEqualTo("""{"start":1,"end":5}""")
    assertThat(adapter.fromJson("""{"start":1}""")).isEqualTo(ValueClassWithTransient(1, 7, 8))
    // The transient property is ignored when it is present in the JSON.
    assertThat(adapter.fromJson("""{"start":1,"step":3}"""))
      .isEqualTo(ValueClassWithTransient(1, 7, 8))
  }

  @Test
  fun valueClassWithInlineValueClassProperty() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<ValueClassWithInlineProperty>()

    val json = """{"x":1,"inline":2}"""
    val value = ValueClassWithInlineProperty(1, TopLevelInlineValueClass(2))
    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
    assertThat(adapter.fromJson("""{"x":2}""")).isEqualTo(ValueClassWithInlineProperty(2))
  }

  data class DataClassWithInlineDefaults(
    val x: Int,
    val nullable: TopLevelInlineValueClass? = null,
    val nonNull: TopLevelInlineValueClass = TopLevelInlineValueClass(1),
  )

  @Test
  fun dataClassWithInlineValueClassDefaults() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<DataClassWithInlineDefaults>()

    val json = """{"x":1,"nullable":2,"nonNull":3}"""
    val value =
      DataClassWithInlineDefaults(1, TopLevelInlineValueClass(2), TopLevelInlineValueClass(3))
    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
    assertThat(adapter.fromJson("""{"x":2}""")).isEqualTo(DataClassWithInlineDefaults(2))
  }

  class TopLevelInlineValueClassConsumer(val inline: TopLevelInlineValueClass)

  @Test
  fun inlineValueClassConsumer() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<TopLevelInlineValueClassConsumer>()

    val json = """{"inline":1}"""
    val decoded = adapter.fromJson(json)!!
    assertThat(decoded.inline).isEqualTo(TopLevelInlineValueClass(1))
    assertThat(adapter.toJson(decoded)).isEqualTo(json)
  }

  class MultiPropertyValueClassConsumer(
    val value: MultiPropertyValueClass,
    val withDefault: MultiPropertyValueClass = MultiPropertyValueClass(b = "x"),
  )

  @Test
  fun multiPropertyValueClassConsumer() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<MultiPropertyValueClassConsumer>()

    val json = """{"value":{"a":1,"b":"two","c":3},"withDefault":{"a":4,"b":"five","c":6}}"""
    val decoded = adapter.fromJson(json)!!
    assertThat(decoded.value).isEqualTo(MultiPropertyValueClass(1, "two", 3))
    assertThat(decoded.withDefault).isEqualTo(MultiPropertyValueClass(4, "five", 6))
    assertThat(adapter.toJson(decoded)).isEqualTo(json)

    val decodedWithDefault = adapter.fromJson("""{"value":{"b":"two"}}""")!!
    assertThat(decodedWithDefault.value).isEqualTo(MultiPropertyValueClass(b = "two"))
    assertThat(decodedWithDefault.withDefault).isEqualTo(MultiPropertyValueClass(b = "x"))
  }

  /**
   * Nested and top-level inline value classes must serialize the same way. KM names a nested class
   * `pkg/Outer.Inner`, which must map to the JVM binary name `pkg.Outer$Inner` for detection.
   */
  @Test
  fun nestedAndTopLevelInlineValueClassesMatch() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val nestedAdapter = moshi.adapter<NestedInlineValueClassConsumer>()
    val topLevelAdapter = moshi.adapter<TopLevelInlineValueClassConsumer>()

    val nestedJson = nestedAdapter.toJson(NestedInlineValueClassConsumer(InlineValueClass(3)))
    val topLevelJson =
      topLevelAdapter.toJson(TopLevelInlineValueClassConsumer(TopLevelInlineValueClass(3)))
    assertThat(nestedJson).isEqualTo("""{"inline":3}""")
    assertThat(topLevelJson).isEqualTo(nestedJson)

    assertThat(nestedAdapter.fromJson("""{"inline":42}"""))
      .isEqualTo(NestedInlineValueClassConsumer(InlineValueClass(42)))
    assertThat(topLevelAdapter.fromJson("""{"inline":42}""")!!.inline)
      .isEqualTo(TopLevelInlineValueClass(42))
  }

  data class NestedInlineValueClassConsumer(val inline: InlineValueClass)

  data class InlineModifierConsumer(
    val required: InlineModifierValueClass,
    val nonNull: InlineModifierValueClass = InlineModifierValueClass(1),
    val nullable: InlineModifierValueClass? = null,
  )

  @Test
  fun inlineModifierValueClass() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<InlineModifierValueClass>()

    assertThat(adapter.toJson(InlineModifierValueClass(5))).isEqualTo("""{"i":5}""")
    assertThat(adapter.fromJson("""{"i":6}""")).isEqualTo(InlineModifierValueClass(6))
    assertThat(adapter.fromJson("""{}""")).isEqualTo(InlineModifierValueClass(0))
  }

  @Test
  fun inlineModifierValueClassConsumer() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<InlineModifierConsumer>()

    val json = """{"required":{"i":1},"nonNull":{"i":2},"nullable":{"i":3}}"""
    val value =
      InlineModifierConsumer(
        InlineModifierValueClass(1),
        InlineModifierValueClass(2),
        InlineModifierValueClass(3),
      )
    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
    assertThat(adapter.fromJson("""{"required":{"i":4}}"""))
      .isEqualTo(InlineModifierConsumer(InlineModifierValueClass(4)))
  }

  // Body properties of nullable inline value class types. On the JVM, a `Label?` that wraps a
  // `String?` is a boxed `Label`, and a `Label?` that wraps a `String` is a bare `String`. Nested
  // classes are tested too because a nested class detection bug used to hide bugs here.
  //
  // A `null` underlying value is written as `null`, so a nullable property reads `null` and
  // `Label(null)` back as `null`.

  class NestedNullableTextRow {
    @JvmInline value class Label(val text: String?)

    var label: Label? = null
  }

  class TopLevelNullableTextRow {
    var label: TopLevelNullableTextLabel? = null
  }

  class NestedTextRow {
    @JvmInline value class Label(val text: String)

    var label: Label? = null
  }

  class TopLevelTextRow {
    var label: TopLevelTextLabel? = null
  }

  data class NestedNullableTextConstructorRow(
    val label: NestedNullableTextRow.Label? = NestedNullableTextRow.Label("default")
  )

  @Test
  fun nestedNullableUnderlyingValueClassBodyPropertyWrite() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<NestedNullableTextRow>()
    fun row(label: NestedNullableTextRow.Label?) =
      NestedNullableTextRow().apply { this.label = label }

    assertThat(adapter.toJson(row(null))).isEqualTo("""{}""")
    assertThat(adapter.toJson(row(NestedNullableTextRow.Label(null)))).isEqualTo("""{}""")
    assertThat(adapter.toJson(row(NestedNullableTextRow.Label("hi"))))
      .isEqualTo("""{"label":"hi"}""")

    val serializeNulls = adapter.serializeNulls()
    assertThat(serializeNulls.toJson(row(null))).isEqualTo("""{"label":null}""")
    assertThat(serializeNulls.toJson(row(NestedNullableTextRow.Label(null))))
      .isEqualTo("""{"label":null}""")
  }

  @Test
  fun nestedNullableUnderlyingValueClassBodyPropertyRead() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<NestedNullableTextRow>()

    assertThat(adapter.fromJson("""{}""")!!.label).isNull()
    assertThat(adapter.fromJson("""{"label":null}""")!!.label).isNull()
    assertThat(adapter.fromJson("""{"label":"hi"}""")!!.label)
      .isEqualTo(NestedNullableTextRow.Label("hi"))
  }

  @Test
  fun topLevelNullableUnderlyingValueClassBodyPropertyWrite() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<TopLevelNullableTextRow>()
    fun row(label: TopLevelNullableTextLabel?) =
      TopLevelNullableTextRow().apply { this.label = label }

    assertThat(adapter.toJson(row(null))).isEqualTo("""{}""")
    assertThat(adapter.toJson(row(TopLevelNullableTextLabel(null)))).isEqualTo("""{}""")
    assertThat(adapter.toJson(row(TopLevelNullableTextLabel("hi")))).isEqualTo("""{"label":"hi"}""")

    val serializeNulls = adapter.serializeNulls()
    assertThat(serializeNulls.toJson(row(null))).isEqualTo("""{"label":null}""")
    assertThat(serializeNulls.toJson(row(TopLevelNullableTextLabel(null))))
      .isEqualTo("""{"label":null}""")
  }

  @Test
  fun topLevelNullableUnderlyingValueClassBodyPropertyRead() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<TopLevelNullableTextRow>()

    assertThat(adapter.fromJson("""{}""")!!.label).isNull()
    assertThat(adapter.fromJson("""{"label":null}""")!!.label).isNull()
    assertThat(adapter.fromJson("""{"label":"hi"}""")!!.label)
      .isEqualTo(TopLevelNullableTextLabel("hi"))
  }

  /** `moshi-kotlin` 1.15.2 writes a null property of this shape as `{"label":{}}`. */
  @Test
  fun nestedNonNullUnderlyingValueClassBodyPropertyWrite() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<NestedTextRow>()
    fun row(label: NestedTextRow.Label?) = NestedTextRow().apply { this.label = label }

    assertThat(adapter.toJson(row(null))).isEqualTo("""{}""")
    assertThat(adapter.serializeNulls().toJson(row(null))).isEqualTo("""{"label":null}""")
    assertThat(adapter.toJson(row(NestedTextRow.Label("hi")))).isEqualTo("""{"label":"hi"}""")
  }

  @Test
  fun nestedNonNullUnderlyingValueClassBodyPropertyRead() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<NestedTextRow>()

    assertThat(adapter.fromJson("""{}""")!!.label).isNull()
    assertThat(adapter.fromJson("""{"label":null}""")!!.label).isNull()
    assertThat(adapter.fromJson("""{"label":"hi"}""")!!.label).isEqualTo(NestedTextRow.Label("hi"))
    try {
      adapter.fromJson("""{"label":{}}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected)
        .hasMessageThat()
        .isEqualTo("Expected a string but was BEGIN_OBJECT at path \$.label")
    }
  }

  /** `moshi-kotlin` 1.15.2 writes a null property of this shape as `{"label":{}}`. */
  @Test
  fun topLevelNonNullUnderlyingValueClassBodyPropertyWrite() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<TopLevelTextRow>()
    fun row(label: TopLevelTextLabel?) = TopLevelTextRow().apply { this.label = label }

    assertThat(adapter.toJson(row(null))).isEqualTo("""{}""")
    assertThat(adapter.serializeNulls().toJson(row(null))).isEqualTo("""{"label":null}""")
    assertThat(adapter.toJson(row(TopLevelTextLabel("hi")))).isEqualTo("""{"label":"hi"}""")
  }

  @Test
  fun topLevelNonNullUnderlyingValueClassBodyPropertyRead() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<TopLevelTextRow>()

    assertThat(adapter.fromJson("""{}""")!!.label).isNull()
    assertThat(adapter.fromJson("""{"label":null}""")!!.label).isNull()
    assertThat(adapter.fromJson("""{"label":"hi"}""")!!.label).isEqualTo(TopLevelTextLabel("hi"))
    try {
      adapter.fromJson("""{"label":{}}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected)
        .hasMessageThat()
        .isEqualTo("Expected a string but was BEGIN_OBJECT at path \$.label")
    }
  }

  @Test
  fun nullableUnderlyingValueClassConstructorPropertyWrite() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<NestedNullableTextConstructorRow>()

    assertThat(adapter.toJson(NestedNullableTextConstructorRow(null))).isEqualTo("""{}""")
    assertThat(adapter.toJson(NestedNullableTextConstructorRow(NestedNullableTextRow.Label(null))))
      .isEqualTo("""{}""")
    assertThat(adapter.toJson(NestedNullableTextConstructorRow(NestedNullableTextRow.Label("hi"))))
      .isEqualTo("""{"label":"hi"}""")
  }

  @Test
  fun nullableUnderlyingValueClassConstructorPropertyRead() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<NestedNullableTextConstructorRow>()

    assertThat(adapter.fromJson("""{}""")).isEqualTo(NestedNullableTextConstructorRow())
    assertThat(adapter.fromJson("""{"label":null}"""))
      .isEqualTo(NestedNullableTextConstructorRow(null))
    assertThat(adapter.fromJson("""{"label":"hi"}"""))
      .isEqualTo(NestedNullableTextConstructorRow(NestedNullableTextRow.Label("hi")))
  }

  /**
   * A non-null property reads a JSON `null` as an instance with a `null` underlying value, like
   * kotlinx.serialization. `JsonWriter` leaves null values out by default, so a required
   * constructor parameter reads an absent value the same way.
   */
  @Test
  fun nullableUnderlyingValueClassNonNullProperty() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()

    val constructorAdapter = moshi.adapter<NonNullLabelConstructorRow>()
    val constructorRow =
      NonNullLabelConstructorRow(
        TopLevelNullableTextLabel(null),
        LabelWrapperValueClass(TopLevelNullableTextLabel(null)),
        GenericInlineValueClass(null),
      )
    assertThat(constructorAdapter.toJson(constructorRow)).isEqualTo("""{}""")
    assertThat(constructorAdapter.fromJson("""{}""")).isEqualTo(constructorRow)
    val json = """{"label":null,"wrapper":null,"generic":null}"""
    assertThat(constructorAdapter.serializeNulls().toJson(constructorRow)).isEqualTo(json)
    assertThat(constructorAdapter.fromJson(json)).isEqualTo(constructorRow)

    val bodyAdapter = moshi.adapter<NonNullLabelBodyRow>()
    val bodyRow = bodyAdapter.fromJson("""{"label":null}""")!!
    assertThat(bodyRow.label).isEqualTo(TopLevelNullableTextLabel(null))
    assertThat(bodyAdapter.toJson(bodyRow)).isEqualTo("""{}""")
    // A body property keeps its initial value if the JSON has no value for it.
    assertThat(bodyAdapter.fromJson("""{}""")!!.label)
      .isEqualTo(TopLevelNullableTextLabel("default"))
  }

  /** A JSON `null` is an error if the underlying type of a non-null property is not nullable. */
  @Test
  fun nonNullUnderlyingValueClassNonNullPropertySetToNull() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<TopLevelInlineValueClassConsumer>()

    try {
      adapter.fromJson("""{"inline":null}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected)
        .hasMessageThat()
        .isEqualTo("Non-null value 'inline' was null at \$.inline")
    }
  }

  /** The type argument of a generic inline value class can itself hold the `null`. */
  @Test
  fun nonNullPropertyWithNullUnderlyingValueInTypeArgument() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<GenericLabelConsumer>()

    val value = GenericLabelConsumer(GenericInlineValueClass(TopLevelNullableTextLabel(null)))
    assertThat(adapter.toJson(value)).isEqualTo("""{}""")
    assertThat(adapter.fromJson("""{}""")).isEqualTo(value)
    assertThat(adapter.fromJson("""{"box":null}""")).isEqualTo(value)
  }

  data class GenericLabelConsumer(val box: GenericInlineValueClass<TopLevelNullableTextLabel>)

  /** A `T?` underlying type holds `null` for every type argument, also a star projection. */
  @Test
  fun nonNullPropertyWithStarProjection() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<StarProjectedInlineConsumer>()

    assertThat(adapter.fromJson("""{"box":"a"}""")!!.box.value).isEqualTo("a")
    assertThat(adapter.fromJson("""{}""")!!.box.value).isNull()
    assertThat(adapter.fromJson("""{"box":null}""")!!.box.value).isNull()
  }

  /**
   * These properties have no instance with a `null` underlying value that the adapter can create,
   * so a `null` or absent value is an error. A `T & Any` underlying type can't hold `null`. A class
   * whose underlying property is ignored is written as an object. A qualified property has a custom
   * adapter.
   */
  @Test
  fun nonNullPropertiesThatCannotHoldNull() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()

    val definitelyNonNullAdapter = moshi.adapter<DefinitelyNonNullInlineConsumer>()
    assertThat(definitelyNonNullAdapter.fromJson("""{"box":"a"}"""))
      .isEqualTo(DefinitelyNonNullInlineConsumer(DefinitelyNonNullInlineValueClass("a")))
    assertMissingOrNull(definitelyNonNullAdapter, "box")

    val ignoredAdapter = moshi.adapter<IgnoredNullablePropertyConsumer>()
    assertThat(ignoredAdapter.fromJson("""{"box":{}}"""))
      .isEqualTo(IgnoredNullablePropertyConsumer(IgnoredNullablePropertyValueClass()))
    assertMissingOrNull(ignoredAdapter, "box")

    val qualifiedAdapter =
      Moshi.Builder()
        .add(MetadataKotlinJsonAdapterFactory())
        .add(PrefixedLabelAdapterFactory)
        .build()
        .adapter<QualifiedLabelConsumer>()
    assertThat(qualifiedAdapter.fromJson("""{"box":"label:a"}""")!!.box)
      .isEqualTo(TopLevelNullableTextLabel("a"))
    assertMissingOrNull(qualifiedAdapter, "box")
  }

  @Retention(AnnotationRetention.RUNTIME) @JsonQualifier annotation class Prefixed

  /** Reads and writes a `@Prefixed` label as a string with a `label:` prefix. */
  object PrefixedLabelAdapterFactory : JsonAdapter.Factory {
    override fun create(type: Type, annotations: Set<Annotation>, moshi: Moshi): JsonAdapter<*>? {
      if (annotations.none { it is Prefixed }) {
        return null
      }
      return object : JsonAdapter<TopLevelNullableTextLabel>() {
          override fun fromJson(reader: JsonReader) =
            TopLevelNullableTextLabel(reader.nextString().removePrefix("label:"))

          override fun toJson(writer: JsonWriter, value: TopLevelNullableTextLabel?) {
            writer.value("label:" + value!!.text)
          }
        }
        .nullSafe()
    }
  }

  private fun assertMissingOrNull(adapter: JsonAdapter<*>, name: String) {
    try {
      adapter.fromJson("""{}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().isEqualTo("Required value '$name' missing at \$")
    }
    try {
      adapter.fromJson("""{"$name":null}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().isEqualTo("Non-null value '$name' was null at \$.$name")
    }
  }

  data class StarProjectedInlineConsumer(val box: NullableGenericInlineValueClass<*>)

  data class DefinitelyNonNullInlineConsumer(val box: DefinitelyNonNullInlineValueClass<String?>)

  data class IgnoredNullablePropertyConsumer(val box: IgnoredNullablePropertyValueClass)

  data class QualifiedLabelConsumer(@Prefixed val box: TopLevelNullableTextLabel)

  /**
   * `kotlin.Result` is an inline value class with a nullable underlying type. The factory does not
   * write it, so a `null` or absent value stays an error.
   */
  @Test
  fun platformInlineValueClassPropertySetToNull() {
    val resultAdapter =
      object : JsonAdapter<Result<String>>() {
        override fun fromJson(reader: JsonReader): Result<String> =
          Result.success(reader.nextString())

        override fun toJson(writer: JsonWriter, value: Result<String>?) {
          writer.value(value!!.getOrNull())
        }
      }
    val moshi =
      Moshi.Builder()
        .add(
          Types.newParameterizedType(Result::class.java, String::class.java),
          resultAdapter.nullSafe(),
        )
        .add(MetadataKotlinJsonAdapterFactory())
        .build()
    val adapter = moshi.adapter<ResultHolder>()

    assertThat(adapter.fromJson("""{"result":"a"}""")!!.result).isEqualTo(Result.success("a"))
    try {
      adapter.fromJson("""{"result":null}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected)
        .hasMessageThat()
        .isEqualTo("Non-null value 'result' was null at \$.result")
    }
    try {
      adapter.fromJson("""{}""")
      fail()
    } catch (expected: JsonDataException) {
      assertThat(expected).hasMessageThat().isEqualTo("Required value 'result' missing at \$")
    }
  }

  class ResultHolder(val result: Result<String>)

  /** A bare value has no JSON object to hold a moshi-sealed type label. */
  @Test
  fun inlineValueClassSealedSubtypeIsAnError() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()

    try {
      moshi.adapter<SealedShape.Circle>()
      fail()
    } catch (expected: IllegalArgumentException) {
      assertThat(expected)
        .hasMessageThat()
        .contains("Sealed subtype ${SealedShape.Circle::class.java.name}")
      assertThat(expected).hasMessageThat().contains("is an inline value class")
    }
    // A full value class has a JSON object, so it can be a sealed subtype.
    assertThat(moshi.adapter<SealedShape.Square>().toJson(SealedShape.Square(2)))
      .isEqualTo("""{"side":2}""")
  }

  @JsonClass(generateAdapter = false, generator = "sealed:type")
  sealed interface SealedShape {
    @JvmInline value class Circle(val radius: Int) : SealedShape

    value class Square(val side: Int) : SealedShape
  }

  data class NonNullLabelConstructorRow(
    val label: TopLevelNullableTextLabel,
    val wrapper: LabelWrapperValueClass,
    val generic: GenericInlineValueClass<String?>,
  )

  class NonNullLabelBodyRow {
    var label: TopLevelNullableTextLabel = TopLevelNullableTextLabel("default")
  }

  data class PrimitiveInlineDefaults(
    val x: Int,
    val nested: NestedInlineValueClass = NestedInlineValueClass(TopLevelInlineValueClass(1)),
    val nullableNested: NestedInlineValueClass? = null,
    val unsigned: UInt = 3u,
    val duration: Duration = 5.milliseconds,
  )

  /**
   * The JVM passes these inline value classes as primitives. That includes ones that wrap another
   * inline value class, and standard library ones whose underlying property is private.
   */
  @Test
  fun inlineValueClassDefaultsWithPrimitiveUnderlyingTypes() {
    val moshi =
      Moshi.Builder()
        .add(UInt::class.java, UIntAdapter())
        .add(Duration::class.java, DurationAdapter())
        .add(MetadataKotlinJsonAdapterFactory())
        .build()
    val adapter = moshi.adapter<PrimitiveInlineDefaults>()

    val json = """{"x":1,"nested":2,"nullableNested":3,"unsigned":4,"duration":6}"""
    val value =
      PrimitiveInlineDefaults(
        1,
        NestedInlineValueClass(TopLevelInlineValueClass(2)),
        NestedInlineValueClass(TopLevelInlineValueClass(3)),
        4u,
        6.milliseconds,
      )
    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
    assertThat(adapter.fromJson("""{"x":2}""")).isEqualTo(PrimitiveInlineDefaults(2))
  }

  data class NullableUnderlyingInlineDefaults(
    val x: Int,
    val label: TopLevelNullableTextLabel = TopLevelNullableTextLabel("a"),
    val nullableLabel: TopLevelNullableTextLabel? = TopLevelNullableTextLabel("b"),
    val inner: NullableInnerValueClass = NullableInnerValueClass(TopLevelInlineValueClass(1)),
    val int: NullableIntValueClass = NullableIntValueClass(2),
    val text: TopLevelTextLabel = TopLevelTextLabel("c"),
  )

  /**
   * An inline value class whose underlying type is nullable is unboxed in the primary constructor
   * and boxed in the synthetic defaults constructor.
   */
  @Test
  fun inlineValueClassDefaultsWithNullableUnderlyingTypes() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<NullableUnderlyingInlineDefaults>()

    assertThat(adapter.fromJson("""{"x":1}""")).isEqualTo(NullableUnderlyingInlineDefaults(1))
    // A JSON null for a non-null property is an instance with a null underlying value.
    assertThat(adapter.fromJson("""{"x":1,"label":null,"inner":null,"int":null}"""))
      .isEqualTo(
        NullableUnderlyingInlineDefaults(
          1,
          label = TopLevelNullableTextLabel(null),
          inner = NullableInnerValueClass(null),
          int = NullableIntValueClass(null),
        )
      )
    assertThat(adapter.fromJson("""{"x":1,"nullableLabel":null}"""))
      .isEqualTo(NullableUnderlyingInlineDefaults(1, nullableLabel = null))

    val json = """{"x":1,"label":"d","nullableLabel":"e","inner":3,"int":4,"text":"f"}"""
    val value =
      NullableUnderlyingInlineDefaults(
        1,
        TopLevelNullableTextLabel("d"),
        TopLevelNullableTextLabel("e"),
        NullableInnerValueClass(TopLevelInlineValueClass(3)),
        NullableIntValueClass(4),
        TopLevelTextLabel("f"),
      )
    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
    assertThat(
        adapter.toJson(
          NullableUnderlyingInlineDefaults(
            1,
            TopLevelNullableTextLabel(null),
            TopLevelNullableTextLabel(null),
            NullableInnerValueClass(null),
            NullableIntValueClass(null),
          )
        )
      )
      .isEqualTo(
        // Null underlying values are left out.
        """{"x":1,"text":"c"}"""
      )
  }

  /**
   * The secondary constructor has the JVM signature that the primary one's defaults constructor
   * would have if its `label` parameter were unboxed. The adapter must call the primary one's.
   */
  data class InlineDefaultsWithSecondaryConstructor(
    val x: Int,
    val label: TopLevelNullableTextLabel = TopLevelNullableTextLabel("a"),
  ) {
    @Suppress("UNUSED_PARAMETER")
    constructor(
      x: Int,
      label: String?,
      mask: Int,
      marker: DefaultConstructorMarker?,
    ) : this(x, TopLevelNullableTextLabel("secondary"))
  }

  @Test
  fun inlineValueClassDefaultsWithSecondaryConstructor() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<InlineDefaultsWithSecondaryConstructor>()

    assertThat(adapter.fromJson("""{"x":1}"""))
      .isEqualTo(InlineDefaultsWithSecondaryConstructor(1, TopLevelNullableTextLabel("a")))
    assertThat(adapter.fromJson("""{"x":1,"label":"b"}"""))
      .isEqualTo(InlineDefaultsWithSecondaryConstructor(1, TopLevelNullableTextLabel("b")))
  }

  data class GenericInlineDefaults(
    val x: Int,
    val box: GenericInlineValueClass<String> = GenericInlineValueClass("a"),
    val nonNullBox: NonNullGenericInlineValueClass<String> = NonNullGenericInlineValueClass("b"),
  )

  /** The defaults constructor takes a boxed `box` and an unboxed `nonNullBox`. */
  @Test
  fun genericInlineValueClassDefaults() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<GenericInlineDefaults>()

    val json = """{"x":1,"box":"c","nonNullBox":"d"}"""
    val value =
      GenericInlineDefaults(1, GenericInlineValueClass("c"), NonNullGenericInlineValueClass("d"))
    assertThat(adapter.toJson(value)).isEqualTo(json)
    assertThat(adapter.fromJson(json)).isEqualTo(value)
    assertThat(adapter.fromJson("""{"x":2}""")).isEqualTo(GenericInlineDefaults(2))
  }

  data class GenericInlineProperties(
    val int: GenericInlineValueClass<Int>,
    val list: ListInlineValueClass<String>,
    val inline: GenericInlineValueClass<TopLevelInlineValueClass>,
    val map: GenericInlineValueClass<Map<String, Int>>,
    val nested: NestedGenericInlineValueClass<Int>,
  ) {
    var body: GenericInlineValueClass<Int> = GenericInlineValueClass(0)
  }

  @JvmInline value class NestedGenericInlineValueClass<T>(val value: T)

  /**
   * The JVM stores a non-null generic inline value class unboxed, with no type argument. The
   * adapter reads the type argument from Kotlin metadata.
   */
  @Test
  fun genericInlineValueClassProperties() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<GenericInlineProperties>()

    val json = """{"int":1,"list":["a"],"inline":2,"map":{"k":3},"nested":4,"body":5}"""
    val value =
      GenericInlineProperties(
        GenericInlineValueClass(1),
        ListInlineValueClass(listOf("a")),
        GenericInlineValueClass(TopLevelInlineValueClass(2)),
        GenericInlineValueClass(mapOf("k" to 3)),
        NestedGenericInlineValueClass(4),
      )
    value.body = GenericInlineValueClass(5)
    assertThat(adapter.toJson(value)).isEqualTo(json)

    val read = adapter.fromJson(json)!!
    assertThat(read).isEqualTo(value)
    // These fail if the adapter read a type argument as a Double. The values are compared as
    // `Any`, because Kotlin converts any `Number` when it reads one as an `Int`.
    assertThat(read.int.value as Any).isEqualTo(1)
    assertThat(read.map.value.getValue("k") as Any).isEqualTo(3)
    assertThat(read.nested.value as Any).isEqualTo(4)
    assertThat(read.body.value as Any).isEqualTo(5)
  }

  data class GenericInlineHolder<T>(val box: GenericInlineValueClass<T>)

  @Test
  fun genericInlineValueClassPropertyWithTypeParameter() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<GenericInlineHolder<Int>>()

    val json = """{"box":1}"""
    assertThat(adapter.toJson(GenericInlineHolder(GenericInlineValueClass(1)))).isEqualTo(json)
    assertThat(adapter.fromJson(json)!!.box.value as Any).isEqualTo(1)
  }

  open class GenericInlineBase<T> {
    var boxes: GenericInlineValueClass<List<T>> = GenericInlineValueClass(emptyList())
  }

  class GenericInlineSub<X, Y>(val x: X) : GenericInlineBase<Y>()

  /** The type parameter of an inherited property belongs to the superclass. */
  @Test
  fun genericInlineValueClassPropertyFromSuperclass() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<GenericInlineSub<String, Int>>()

    val json = """{"x":"a","boxes":[1,2]}"""
    val read = adapter.fromJson(json)!!
    assertThat(read.x).isEqualTo("a")
    assertThat(read.boxes.value[0] as Any).isEqualTo(1)
    assertThat(adapter.toJson(read)).isEqualTo(json)
  }

  data class NullableGenericInlineConsumer(
    val box: GenericInlineValueClass<Int>?,
    val absent: GenericInlineValueClass<String>? = null,
  )

  /** The JVM stores a nullable generic inline value class boxed, with its type argument. */
  @Test
  fun nullableGenericInlineValueClassProperty() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<NullableGenericInlineConsumer>()

    val json = """{"box":4}"""
    assertThat(adapter.toJson(NullableGenericInlineConsumer(GenericInlineValueClass(4))))
      .isEqualTo(json)
    val read = adapter.fromJson(json)!!
    // Fails if the adapter read the type argument as a Double. The value is compared as `Any`,
    // because Kotlin converts any `Number` when it reads one as an `Int`.
    assertThat(read.box!!.value as Any).isEqualTo(4)
    assertThat(read.absent).isNull()
  }

  data class TransientInlineParameters(
    val x: Int,
    @Transient val inline: TopLevelInlineValueClass = TopLevelInlineValueClass(1),
    @Transient
    val nested: NestedInlineValueClass = NestedInlineValueClass(TopLevelInlineValueClass(2)),
    @Transient val text: TopLevelTextLabel = TopLevelTextLabel("a"),
    @Transient val label: TopLevelNullableTextLabel = TopLevelNullableTextLabel("b"),
    @Transient val generic: GenericInlineValueClass<String> = GenericInlineValueClass("c"),
    @Transient val unsigned: UInt = 3u,
    val present: NestedInlineValueClass = NestedInlineValueClass(TopLevelInlineValueClass(4)),
  )

  @Test
  fun transientInlineValueClassParameters() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<TransientInlineParameters>()

    assertThat(adapter.fromJson("""{"x":1}""")).isEqualTo(TransientInlineParameters(1))
    assertThat(adapter.fromJson("""{"x":1,"present":5}"""))
      .isEqualTo(
        TransientInlineParameters(
          1,
          present = NestedInlineValueClass(TopLevelInlineValueClass(5)),
        )
      )
    assertThat(adapter.toJson(TransientInlineParameters(1))).isEqualTo("""{"x":1,"present":4}""")
  }

  @Test
  fun inlineValueClassThatWrapsNullableUnderlyingInlineClass() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<LabelWrapperValueClass>()

    val value = LabelWrapperValueClass(TopLevelNullableTextLabel("b"))
    assertThat(adapter.toJson(value)).isEqualTo(""""b"""")
    assertThat(adapter.fromJson(""""b"""")).isEqualTo(value)
  }

  /** With no value to write, a class whose only property is ignored keeps the object form. */
  @Test
  fun inlineValueClassWithIgnoredProperty() {
    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter<IgnoredPropertyValueClass>()

    assertThat(adapter.toJson(IgnoredPropertyValueClass(3))).isEqualTo("""{}""")
    assertThat(adapter.fromJson("""{}""")).isEqualTo(IgnoredPropertyValueClass(7))
    assertThat(adapter.fromJson("""{"i":3}""")).isEqualTo(IgnoredPropertyValueClass(7))
  }

  class UIntAdapter : JsonAdapter<UInt>() {
    override fun fromJson(reader: JsonReader): UInt = reader.nextInt().toUInt()

    override fun toJson(writer: JsonWriter, value: UInt?) {
      writer.value(value!!.toLong())
    }
  }

  class DurationAdapter : JsonAdapter<Duration>() {
    override fun fromJson(reader: JsonReader): Duration = reader.nextLong().milliseconds

    override fun toJson(writer: JsonWriter, value: Duration?) {
      writer.value(value!!.inWholeMilliseconds)
    }
  }

  private fun <T> mapWildcardsParameterizedTest(type: Class<T>, json: String, value: T) {
    // Ensure the map was created with the expected wildcards of a Kotlin map.
    val fieldType = type.getDeclaredField("map").genericType
    val fieldTypeArguments = (fieldType as ParameterizedType).actualTypeArguments
    assertThat(fieldTypeArguments[0]).isNotInstanceOf(WildcardType::class.java)
    assertThat(fieldTypeArguments[1]).isInstanceOf(WildcardType::class.java)

    val moshi = Moshi.Builder().add(MetadataKotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter(type)

    @Suppress("DEPRECATION")
    Assertions.assertThat(adapter.fromJson(json)).isEqualToComparingFieldByFieldRecursively(value)
    assertThat(adapter.toJson(value)).isEqualTo(json)
  }
}

// Top-level counterpart to the nested InlineValueClass.
@JvmInline value class TopLevelInlineValueClass(val i: Int = 0)

// An inline value class declared with the `inline` modifier instead of `@JvmInline`. Kotlin 2.5.0
// ignores `inline` when full value classes are enabled, so this only compiles to an inline value
// class on Kotlin 2.5.20 or later.
inline value class InlineModifierValueClass(val i: Int = 0)

// Top-level counterparts to NestedNullableTextRow.Label and NestedTextRow.Label.
@JvmInline value class TopLevelNullableTextLabel(val text: String?)

@JvmInline value class TopLevelTextLabel(val text: String)

// Inline value classes whose JVM form depends on another type.
@JvmInline value class NestedInlineValueClass(val inner: TopLevelInlineValueClass)

@JvmInline value class NullableInnerValueClass(val inner: TopLevelInlineValueClass?)

@JvmInline value class NullableIntValueClass(val i: Int?)

@JvmInline value class GenericInlineValueClass<T>(val value: T)

@JvmInline value class NonNullGenericInlineValueClass<T : Any>(val value: T)

@JvmInline value class ListInlineValueClass<T>(val items: List<T>)

@JvmInline
value class LabelWrapperValueClass(
  val label: TopLevelNullableTextLabel = TopLevelNullableTextLabel("a")
)

@JvmInline value class IgnoredPropertyValueClass(@Json(ignore = true) val i: Int = 7)

// Value classes with multiple properties (Kotlin 2.5+, -Xfull-value-classes). On the JVM these
// compile to regular classes with no constructor-impl/box-impl functions.
value class MultiPropertyValueClass(val a: Int = 3, val b: String, val c: Int = 4)

// A single-property value class without @JvmInline also compiles to a regular class.
value class SinglePropertyValueClass(val i: Int = 0)

// Defaults that read earlier constructor parameters.
value class ValueClassWithDependentDefaults(
  val start: Int,
  val end: Int = start + 1,
  val name: String = "r$start",
)

// A transient property whose default is read by a later default.
value class ValueClassWithTransient(
  val start: Int,
  @Transient val step: Int = 7,
  val end: Int = start + step,
)

// A full value class that holds an inline value class.
value class ValueClassWithInlineProperty(val x: Int, val inline: TopLevelInlineValueClass? = null)

@JvmInline
value class IgnoredNullablePropertyValueClass(@Json(ignore = true) val text: String? = "default")

@JvmInline value class NullableGenericInlineValueClass<T>(val value: T?)

@JvmInline value class DefinitelyNonNullInlineValueClass<T>(val value: T & Any)
