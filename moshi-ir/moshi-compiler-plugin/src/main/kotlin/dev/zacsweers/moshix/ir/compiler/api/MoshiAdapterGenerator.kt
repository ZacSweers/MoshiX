// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.moshix.ir.compiler.api

import dev.zacsweers.metro.compiler.compat.CompatContext
import dev.zacsweers.moshix.ir.compiler.MoshiSymbols
import dev.zacsweers.moshix.ir.compiler.api.FromJsonComponent.ParameterOnly
import dev.zacsweers.moshix.ir.compiler.api.FromJsonComponent.ParameterProperty
import dev.zacsweers.moshix.ir.compiler.api.FromJsonComponent.PropertyOnly
import dev.zacsweers.moshix.ir.compiler.jsonIgnore
import dev.zacsweers.moshix.ir.compiler.jsonIgnoreFromAnywhere
import dev.zacsweers.moshix.ir.compiler.util.NameAllocator
import dev.zacsweers.moshix.ir.compiler.util.addOverride
import dev.zacsweers.moshix.ir.compiler.util.addSimpleDelegatingConstructor
import dev.zacsweers.moshix.ir.compiler.util.buildBlockBody
import dev.zacsweers.moshix.ir.compiler.util.copyTypeParametersFrom
import dev.zacsweers.moshix.ir.compiler.util.createIrBuilder
import dev.zacsweers.moshix.ir.compiler.util.defaultPrimitiveValue
import dev.zacsweers.moshix.ir.compiler.util.generateToStringFun
import dev.zacsweers.moshix.ir.compiler.util.irAnd
import dev.zacsweers.moshix.ir.compiler.util.irBinOp
import dev.zacsweers.moshix.ir.compiler.util.irType
import dev.zacsweers.moshix.ir.compiler.util.isTransient
import dev.zacsweers.moshix.ir.compiler.util.joinToIrAnd
import dev.zacsweers.moshix.ir.compiler.util.rawType
import dev.zacsweers.moshix.ir.compiler.util.rawTypeOrNull
import org.jetbrains.kotlin.backend.common.extensions.IrPluginContext
import org.jetbrains.kotlin.backend.common.lower.DeclarationIrBuilder
import org.jetbrains.kotlin.backend.common.lower.irIfThen
import org.jetbrains.kotlin.backend.common.lower.irNot
import org.jetbrains.kotlin.backend.common.lower.irThrow
import org.jetbrains.kotlin.descriptors.ClassKind
import org.jetbrains.kotlin.descriptors.DescriptorVisibilities
import org.jetbrains.kotlin.descriptors.InlineClassRepresentation
import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.ir.builders.IrBuilderWithScope
import org.jetbrains.kotlin.ir.builders.declarations.addField
import org.jetbrains.kotlin.ir.builders.declarations.addValueParameter
import org.jetbrains.kotlin.ir.builders.declarations.buildClass
import org.jetbrains.kotlin.ir.builders.declarations.buildValueParameter
import org.jetbrains.kotlin.ir.builders.irBlock
import org.jetbrains.kotlin.ir.builders.irBlockBody
import org.jetbrains.kotlin.ir.builders.irBoolean
import org.jetbrains.kotlin.ir.builders.irBranch
import org.jetbrains.kotlin.ir.builders.irCall
import org.jetbrains.kotlin.ir.builders.irConcat
import org.jetbrains.kotlin.ir.builders.irElseBranch
import org.jetbrains.kotlin.ir.builders.irEquals
import org.jetbrains.kotlin.ir.builders.irEqualsNull
import org.jetbrains.kotlin.ir.builders.irExprBody
import org.jetbrains.kotlin.ir.builders.irGet
import org.jetbrains.kotlin.ir.builders.irGetField
import org.jetbrains.kotlin.ir.builders.irIfThenElse
import org.jetbrains.kotlin.ir.builders.irImplicitCast
import org.jetbrains.kotlin.ir.builders.irInt
import org.jetbrains.kotlin.ir.builders.irNotEquals
import org.jetbrains.kotlin.ir.builders.irNull
import org.jetbrains.kotlin.ir.builders.irReinterpretCast
import org.jetbrains.kotlin.ir.builders.irReturn
import org.jetbrains.kotlin.ir.builders.irReturnUnit
import org.jetbrains.kotlin.ir.builders.irSet
import org.jetbrains.kotlin.ir.builders.irString
import org.jetbrains.kotlin.ir.builders.irTemporary
import org.jetbrains.kotlin.ir.builders.irVararg
import org.jetbrains.kotlin.ir.builders.irWhen
import org.jetbrains.kotlin.ir.builders.irWhile
import org.jetbrains.kotlin.ir.declarations.IrClass
import org.jetbrains.kotlin.ir.declarations.IrConstructor
import org.jetbrains.kotlin.ir.declarations.IrDeclarationOrigin
import org.jetbrains.kotlin.ir.declarations.IrFactory
import org.jetbrains.kotlin.ir.declarations.IrField
import org.jetbrains.kotlin.ir.declarations.IrFunction
import org.jetbrains.kotlin.ir.declarations.IrValueParameter
import org.jetbrains.kotlin.ir.declarations.IrVariable
import org.jetbrains.kotlin.ir.expressions.IrExpression
import org.jetbrains.kotlin.ir.expressions.addArgument
import org.jetbrains.kotlin.ir.symbols.IrConstructorSymbol
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.IrSimpleType
import org.jetbrains.kotlin.ir.types.IrType
import org.jetbrains.kotlin.ir.types.IrTypeArgument
import org.jetbrains.kotlin.ir.types.SimpleTypeNullability
import org.jetbrains.kotlin.ir.types.classOrNull
import org.jetbrains.kotlin.ir.types.classifierOrFail
import org.jetbrains.kotlin.ir.types.classifierOrNull
import org.jetbrains.kotlin.ir.types.createType
import org.jetbrains.kotlin.ir.types.isMarkedNullable
import org.jetbrains.kotlin.ir.types.isPrimitiveType
import org.jetbrains.kotlin.ir.types.makeNotNull
import org.jetbrains.kotlin.ir.types.makeNullable
import org.jetbrains.kotlin.ir.types.typeOrNull
import org.jetbrains.kotlin.ir.types.typeWith
import org.jetbrains.kotlin.ir.util.constructors
import org.jetbrains.kotlin.ir.util.deepCopyWithSymbols
import org.jetbrains.kotlin.ir.util.fqNameWhenAvailable
import org.jetbrains.kotlin.ir.util.getPropertyGetter
import org.jetbrains.kotlin.ir.util.getSimpleFunction
import org.jetbrains.kotlin.ir.util.nonDispatchParameters
import org.jetbrains.kotlin.ir.util.packageFqName
import org.jetbrains.kotlin.ir.util.primaryConstructor
import org.jetbrains.kotlin.ir.util.properties
import org.jetbrains.kotlin.ir.util.statements
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.util.OperatorNameConventions

/**
 * Returns true if this is an inline value class, declared with `inline` (Kotlin 2.5.20+) or
 * `@JvmInline`. Full value classes return false, including ones with a single property.
 *
 * This checks the compiler's value class representation. The `@JvmInline` annotation is not enough
 * because the `inline` modifier does not need it. `valueClassRepresentation` is an IR API, but its
 * types are in the K1 descriptors package, so lint reports it.
 */
@Suppress("KotlincFE10")
private val IrClass.isInlineValueClass: Boolean
  get() = valueClassRepresentation is InlineClassRepresentation<*>

/**
 * Returns the inline value class that this non-null type refers to, or null. Nullable types return
 * null because the backend can pass a null value for them without unboxing it.
 */
@OptIn(UnsafeDuringIrConstructionAPI::class)
private fun IrType.nonNullInlineClassOrNull(): IrClass? {
  if (isMarkedNullable()) {
    return null
  }
  val irClass = classOrNull?.owner ?: return null
  if (!irClass.isInlineValueClass) {
    return null
  }
  return irClass
}

/**
 * Returns the JVM primitive type that the JVM passes this type as, or null if this is not an inline
 * value class type that the JVM passes as a primitive.
 *
 * The JVM passes a non-null inline value class as a primitive if its underlying type is a non-null
 * primitive. It unboxes nested inline value classes in one step, so `Outer(val inner: Inner)` with
 * `Inner(val i: Int)` is an `int`. This matches `InlineClassAbi.unboxType` in the Kotlin compiler.
 */
private fun IrType.unboxedPrimitiveType(): IrType? {
  var type = nonNullInlineClassOrNull()?.inlineClassUnderlyingType ?: return null
  while (true) {
    type = type.nonNullInlineClassOrNull()?.inlineClassUnderlyingType ?: break
  }
  return type.takeIf { it.isPrimitiveType() }
}

/**
 * The underlying type of this inline value class, or null if this is not one. This reads the
 * compiler's value class representation, like [isInlineValueClass]. It also works for classes from
 * other modules whose underlying property is private.
 */
@Suppress("KotlincFE10")
private val IrClass.inlineClassUnderlyingType: IrType?
  get() = (valueClassRepresentation as? InlineClassRepresentation<IrSimpleType>)?.underlyingType

/** Returns true if this is a definitely non-null type, like `T & Any`. */
private fun IrType.isDefinitelyNotNull(): Boolean =
  (this as? IrSimpleType)?.nullability == SimpleTypeNullability.DEFINITELY_NOT_NULL

/**
 * Returns true if the underlying property of this inline value class is transient or ignored.
 * [constructor] is its primary constructor. Such a class is written as an object, because it has no
 * value to write.
 */
@OptIn(UnsafeDuringIrConstructionAPI::class)
private fun IrClass.hasIgnoredUnderlyingProperty(constructor: IrConstructor): Boolean {
  val parameter = constructor.nonDispatchParameters.singleOrNull() ?: return false
  if (parameter.jsonIgnore()) {
    return true
  }
  val property = properties.firstOrNull { it.name == parameter.name } ?: return false
  return property.isTransient || property.jsonIgnoreFromAnywhere()
}

/**
 * Returns true if an adapter that this plugin generates can call this constructor of [irClass]. An
 * `internal` constructor is callable only from the module that declares it.
 *
 * `visibility` is an IR API, but its type is in the K1 descriptors package, so lint reports it.
 */
@Suppress("KotlincFE10")
private fun IrConstructor.isCallableFromGeneratedAdapter(irClass: IrClass): Boolean =
  visibility == DescriptorVisibilities.PUBLIC ||
    (visibility == DescriptorVisibilities.INTERNAL &&
      irClass.origin != IrDeclarationOrigin.IR_EXTERNAL_DECLARATION_STUB)

internal class MoshiAdapterGenerator(
  private val pluginContext: IrPluginContext,
  private val moshiSymbols: MoshiSymbols,
  private val target: TargetType,
  private val propertyList: List<PropertyGenerator>,
  /**
   * If true, the adapter of an inline value class reads and writes the underlying value with no
   * enclosing JSON object, like kotlinx.serialization. If false, it reads and writes an object.
   */
  private val inlineValueClasses: Boolean,
  private val compatContext: CompatContext,
) : AdapterGenerator, CompatContext by compatContext {
  private val nonTransientProperties = propertyList.filterNot { it.isTransientOrIgnored }
  private val className = target.irType.rawType()
  private val visibility = target.visibility
  private val typeVariables = target.typeVariables

  private val nameAllocator = NameAllocator()
  private val packageName = className.packageFqName!!.asString()
  private val simpleNames =
    className.fqNameWhenAvailable!!
      .asString()
      .removePrefix(packageName)
      .removePrefix(".")
      .split(".")
  private val adapterName = "${simpleNames.joinToString(separator = "_")}JsonAdapter"

  private fun irType(
    classId: ClassId,
    nullable: Boolean = false,
    arguments: List<IrTypeArgument> = emptyList(),
  ) = pluginContext.irType(classId, nullable, arguments)

  override fun prepare(): PreparedAdapter {
    val reservedSimpleNames = mutableSetOf<String>()
    for (property in nonTransientProperties) {
      // Allocate names for simple property types first to avoid collisions
      // See https://github.com/square/moshi/issues/1277
      property.target.type.rawTypeOrNull()?.name?.identifier?.let { simpleNameToReserve ->
        if (reservedSimpleNames.add(simpleNameToReserve)) {
          nameAllocator.newName(simpleNameToReserve)
        }
      }
      property.allocateNames(nameAllocator)
    }

    val generatedAdapter = pluginContext.irFactory.generateType()
    return PreparedAdapter(generatedAdapter)
  }

  private fun IrFactory.generateType(): IrClass {
    val adapterCls = buildClass {
      name = Name.identifier(adapterName)
      modality = Modality.FINAL
      kind = ClassKind.CLASS
      visibility = this@MoshiAdapterGenerator.visibility // always public or internal
    }

    adapterCls.origin = MoshiOrigin
    val isGeneric = typeVariables.isNotEmpty()
    val typeRemapper = adapterCls.copyTypeParametersFrom(typeVariables)
    val generatedTargetType = typeRemapper.remapType(target.irType)
    val propertyList = propertyList.map { it.remapTypes(typeRemapper) }
    val nonTransientProperties = propertyList.filterNot { it.isTransientOrIgnored }
    val targetConstructorParams =
      target.constructor.parameters
        .mapValues { (_, param) -> param.remapTypes(typeRemapper) }
        .mapKeys { (_, param) -> param.index }

    val adapterReceiver =
      buildValueParameter(adapterCls) {
        name = Name.special("<this>")
        type = adapterCls.typeWith()
        origin = IrDeclarationOrigin.INSTANCE_RECEIVER
      }
    adapterCls.thisReceiver = adapterReceiver
    adapterCls.superTypes =
      listOf(
        irType(ClassId.fromString("com/squareup/moshi/JsonAdapter"))
          .classifierOrFail
          .typeWith(generatedTargetType)
      )

    val ctor = adapterCls.generateConstructor(isGeneric)

    // The underlying property of an inline value class that is written as a bare value. If the
    // property is transient or ignored, there is no value to write, so the class keeps the object
    // form.
    val inlineProperty =
      if (inlineValueClasses && target.irClass.isInlineValueClass) {
        nonTransientProperties.singleOrNull { it.hasConstructorParameter }
      } else {
        null
      }
    // A bare value has no place for other properties, so only the underlying one needs an adapter.
    val jsonProperties = inlineProperty?.let(::listOf) ?: nonTransientProperties

    val adapterProperties = mutableMapOf<DelegateKey, IrField>()
    for (uniqueAdapter in jsonProperties.distinctBy { it.delegateKey }) {
      adapterProperties[uniqueAdapter.delegateKey] =
        uniqueAdapter.delegateKey.generateProperty(
          pluginContext,
          moshiSymbols,
          adapterCls,
          ctor.nonDispatchParameters[0],
          ctor.nonDispatchParameters.getOrNull(1),
          uniqueAdapter.name,
        )
    }

    adapterCls.generateToStringFun(pluginContext, simpleNames.joinToString("."))
    if (inlineProperty != null) {
      adapterCls.generateToJsonFun(
        generatedTargetType,
        nonTransientProperties,
        adapterProperties,
        inlineProperty,
      )
      adapterCls.generateInlineFromJsonFun(generatedTargetType, inlineProperty, adapterProperties)
    } else {
      val optionsField = adapterCls.generateOptionsField(nonTransientProperties)
      adapterCls.generateToJsonFun(generatedTargetType, nonTransientProperties, adapterProperties)
      adapterCls.generateFromJsonFun(
        generatedTargetType,
        propertyList,
        nonTransientProperties,
        targetConstructorParams,
        adapterProperties,
        optionsField,
      )
    }

    return adapterCls
  }

  @OptIn(UnsafeDuringIrConstructionAPI::class)
  private fun IrClass.generateConstructor(isGeneric: Boolean): IrConstructor {
    val adapterCls = this
    val ctor =
      adapterCls
        .addSimpleDelegatingConstructor(
          moshiSymbols.jsonAdapter.constructors.single().owner,
          pluginContext.irBuiltIns,
          isPrimary = true,
        )
        .apply {
          addValueParameter {
            name = Name.identifier("moshi")
            type = irType(ClassId.fromString("com/squareup/moshi/Moshi"))
          }
          if (isGeneric) {
            addValueParameter {
              name = Name.identifier("types")
              type =
                pluginContext.irBuiltIns.arrayClass.typeWith(
                  irType(ClassId.fromString("java/lang/reflect/Type"))
                )
            }
          }

          // Replace the body with a new one that adds the size check
          val originalBody = checkNotNull(body)
          buildBlockBody(pluginContext) {
            +originalBody.statements

            // Size check for types array. Must be equal to the number of type parameters
            // require(types.size == 1) {
            //   "TypeVariable mismatch: Expecting 1 type(s) for generic type variables [T], but
            // received
            // ${types.size} with values $types"
            // }
            if (isGeneric) {
              val expectedSize = typeVariables.size
              val receivedSize =
                irTemporary(
                  irCall(moshiSymbols.arraySizeGetter).apply {
                    arguments[0] = irGet(nonDispatchParameters[1])
                  },
                  nameHint = "receivedSize",
                )
              +irIfThen(
                condition = irNotEquals(irGet(receivedSize), irInt(expectedSize)),
                thenPart =
                  irThrow(
                    irCall(pluginContext.irBuiltIns.illegalArgumentExceptionSymbol).apply {
                      arguments[0] =
                        irConcat().apply {
                          addArgument(irString("TypeVariable mismatch: Expecting "))
                          addArgument(irInt(expectedSize))
                          val typeWord = if (expectedSize == 1) "type" else "types"
                          addArgument(irString(" $typeWord for generic type variables ["))
                          addArgument(
                            irString(
                              typeVariables.joinToString(separator = ", ") { it.name.asString() }
                            )
                          )
                          addArgument(irString("], but received "))
                          addArgument(irGet(receivedSize))
                        }
                    }
                  ),
              )
            }
          }
        }

    return ctor
  }

  private fun IrClass.generateOptionsField(
    nonTransientProperties: List<PropertyGenerator>
  ): IrField {
    return addField {
      name = Name.identifier("options")
      type = irType(ClassId.fromString("com/squareup/moshi/JsonReader.Options"))
      visibility = DescriptorVisibilities.PRIVATE
      isFinal = true
    }
      .apply {
        initializer =
          pluginContext.createIrBuilder(symbol).run {
            irExprBody(
              irCall(moshiSymbols.jsonReaderOptionsOf).apply {
                val args = nonTransientProperties.map { irString(it.jsonName) }
                this.arguments[0] = irVararg(pluginContext.irBuiltIns.stringType, args)
              }
            )
          }
      }
  }

  /**
   * Generates `toJson`. If [inlineProperty] is set, the target is an inline value class, and this
   * writes only that property's value with no enclosing object.
   */
  @OptIn(UnsafeDuringIrConstructionAPI::class)
  private fun IrClass.generateToJsonFun(
    generatedTargetType: IrType,
    nonTransientProperties: List<PropertyGenerator>,
    adapterProperties: Map<DelegateKey, IrField>,
    inlineProperty: PropertyGenerator? = null,
  ): IrFunction {
    return addOverride(
        FqName("com.squareup.moshi.JsonAdapter"),
        Name.identifier("toJson").identifier,
        pluginContext.irBuiltIns.unitType,
        modality = Modality.OPEN,
      ) { function ->
        function.nonDispatchParameters.size == 2 &&
          function.nonDispatchParameters[0].type.classifierOrFail == moshiSymbols.jsonWriter
      }
      .apply {
        val writer = addValueParameter {
          name = Name.identifier("writer")
          type =
            moshiSymbols.jsonWriter.createType(hasQuestionMark = false, arguments = emptyList())
        }
        val value = addValueParameter {
          name = Name.identifier("value")
          type = pluginContext.irBuiltIns.anyNType
        }
        body =
          DeclarationIrBuilder(pluginContext, symbol).irBlockBody {
            +irIfThen(
              irEqualsNull(irGet(value)),
              irThrow(
                irCall(
                    // TODO why can't I use kotlin.NullPointerException here?
                    pluginContext
                      .finderForBuiltinsCompat()
                      .findClass(ClassId.fromString("kotlin/KotlinNullPointerException"))!!
                      .constructors
                      .first { it.owner.nonDispatchParameters.size == 1 }
                  )
                  .apply {
                    arguments[0] =
                      irString("value was null! Wrap in .nullSafe() to write nullable values.")
                  }
              ),
            )
            // Cast it up to the actual type
            val castValue =
              irTemporary(
                irImplicitCast(irGet(value), generatedTargetType.makeNotNull()),
                "castValue",
              )
            // adapter.toJson(writer, value.prop)
            fun writeProperty(property: PropertyGenerator) =
              irCall(moshiSymbols.jsonAdapter.getSimpleFunction("toJson")!!).apply {
                // adapter.
                arguments[0] =
                  irGetField(
                    irGet(dispatchReceiverParameter!!),
                    adapterProperties.getValue(property.delegateKey),
                  )
                // writer
                arguments[1] = irGet(writer)
                // value.prop
                arguments[2] =
                  irCall(target.irClass.getPropertyGetter(property.name)!!).apply {
                    arguments[0] = irGet(castValue)
                  }
              }
            if (inlineProperty != null) {
              +writeProperty(inlineProperty)
            } else {
              +irCall(moshiSymbols.jsonWriter.getSimpleFunction("beginObject")!!).apply {
                arguments[0] = irGet(writer)
              }
              for (property in nonTransientProperties) {
                +irCall(moshiSymbols.jsonWriter.getSimpleFunction("name")!!).apply {
                  arguments[0] = irGet(writer)
                  arguments[1] = irString(property.jsonName)
                }
                +writeProperty(property)
              }
              +irCall(moshiSymbols.jsonWriter.getSimpleFunction("endObject")!!).apply {
                arguments[0] = irGet(writer)
              }
            }
            +irReturnUnit()
          }
      }
  }

  /**
   * Generates `fromJson` for an inline value class that is written as a bare value. It reads the
   * underlying value with [property]'s adapter and passes it to the constructor. A null value is an
   * error if the underlying type is not nullable.
   *
   * Moshi wraps generated adapters in `nullSafe()`, so this function never sees a JSON `null` when
   * the adapter is looked up through `Moshi`. See [nullUnderlyingInstance] for how properties of
   * other classes read one.
   */
  @OptIn(UnsafeDuringIrConstructionAPI::class)
  private fun IrClass.generateInlineFromJsonFun(
    generatedTargetType: IrType,
    property: PropertyGenerator,
    adapterProperties: Map<DelegateKey, IrField>,
  ): IrFunction {
    return addOverride(
        FqName("com.squareup.moshi.JsonAdapter"),
        Name.identifier("fromJson").identifier,
        pluginContext.irBuiltIns.anyNType,
        modality = Modality.OPEN,
      ) { function ->
        function.nonDispatchParameters.size == 1 &&
          function.nonDispatchParameters[0].type.classifierOrFail == moshiSymbols.jsonReader
      }
      .apply {
        val readerParam = addValueParameter {
          name = Name.identifier("reader")
          type = irType(ClassId.fromString("com/squareup/moshi/JsonReader"))
        }
        body =
          DeclarationIrBuilder(pluginContext, symbol).irBlockBody {
            val value =
              irTemporary(
                irCall(
                    moshiSymbols.jsonAdapter.getSimpleFunction("fromJson")!!,
                    type = property.target.type.makeNullable(),
                  )
                  .apply {
                    arguments[0] =
                      irGetField(
                        irGet(dispatchReceiverParameter!!),
                        adapterProperties.getValue(property.delegateKey),
                      )
                    arguments[1] = irGet(readerParam)
                  },
                nameHint = "value",
              )
            if (!property.delegateKey.nullable) {
              +irIfThen(
                condition = irEqualsNull(irGet(value)),
                thenPart =
                  irThrow(
                    irCall(moshiSymbols.moshiUtil.getSimpleFunction("unexpectedNull")!!).apply {
                      arguments[0] = irString(property.localName)
                      arguments[1] = irString(property.jsonName)
                      arguments[2] = irGet(readerParam)
                    }
                  ),
              )
            }
            +irReturn(
              irCallTargetConstructor(target.constructor.irConstructor.symbol, generatedTargetType)
                .apply { arguments[0] = irImplicitCast(irGet(value), property.target.type) }
            )
          }
      }
  }

  @OptIn(UnsafeDuringIrConstructionAPI::class)
  private fun IrClass.generateFromJsonFun(
    generatedTargetType: IrType,
    propertyList: List<PropertyGenerator>,
    nonTransientProperties: List<PropertyGenerator>,
    targetConstructorParams: Map<Int, TargetParameter>,
    adapterProperties: Map<DelegateKey, IrField>,
    optionsField: IrField,
  ): IrFunction {
    return addOverride(
        FqName("com.squareup.moshi.JsonAdapter"),
        Name.identifier("fromJson").identifier,
        pluginContext.irBuiltIns.anyNType,
        modality = Modality.OPEN,
      ) { function ->
        function.nonDispatchParameters.size == 1 &&
          function.nonDispatchParameters[0].type.classifierOrFail == moshiSymbols.jsonReader
      }
      .apply {
        val readerParam = addValueParameter {
          name = Name.identifier("reader")
          type = irType(ClassId.fromString("com/squareup/moshi/JsonReader"))
        }
        body =
          DeclarationIrBuilder(pluginContext, symbol).irBlockBody {
            val localVars = mutableMapOf<String, IrVariable>()
            for (property in nonTransientProperties) {
              localVars[property.localName] = property.generateLocalProperty(this, pluginContext)
              localVars[property.localHasErrorName] =
                property.generateLocalHasErrorProperty(this, pluginContext)
              if (property.hasLocalIsPresentName) {
                localVars[property.localIsPresentName] =
                  property.generateLocalIsPresentProperty(this, pluginContext)
              }
            }

            val errors =
              pluginContext.irBuiltIns.stringType.let { stringType ->
                val stringSetType = pluginContext.irBuiltIns.setClass.typeWith(stringType)
                irTemporary(
                  irCall(
                    moshiSymbols.emptySet,
                    type = stringSetType,
                    typeArguments = listOf(stringType),
                  ),
                  "errors",
                  irType = stringSetType,
                  isMutable = true,
                )
              }

            val propertiesByIndex =
              propertyList
                .asSequence()
                .filter { it.hasConstructorParameter }
                .associateBy { it.target.parameterIndex }
            val components = mutableListOf<FromJsonComponent>()

            // Add parameters (± properties) first, their index matters
            for ((index, parameter) in targetConstructorParams) {
              val property = propertiesByIndex[index]
              components +=
                if (property == null) {
                  ParameterOnly(parameter)
                } else {
                  ParameterProperty(parameter, property)
                }
            }

            // Now add the remaining properties that aren't parameters
            for (property in propertyList) {
              if (property.target.parameterIndex in targetConstructorParams) {
                continue // Already handled
              }
              if (property.isTransientOrIgnored) {
                continue // We don't care about these outside of constructor parameters
              }
              components += PropertyOnly(property)
            }

            // Calculate how many masks we'll need. Round up if it's not evenly divisible by 32
            val propertyCount = targetConstructorParams.size
            val maskCount =
              if (propertyCount == 0) {
                0
              } else {
                (propertyCount + 31) / 32
              }
            // Allocate mask names
            val bitMasks =
              (0 until maskCount).map { irTemporary(irInt(-1), "bitMask$it", isMutable = true) }
            val maskAllSetValues = IntArray(maskCount) { -1 }
            val useDefaultsConstructor =
              components.filterIsInstance<ParameterComponent>().any { it.parameter.hasDefault }

            +irCall(moshiSymbols.jsonReader.getSimpleFunction("beginObject")!!).apply {
              arguments[0] = irGet(readerParam)
            }
            +buildWhileHasNextLoop(
              fieldsHolder = dispatchReceiverParameter!!,
              optionsField = optionsField,
              readerParam = readerParam,
              adapterProperties = adapterProperties,
              localVars = localVars,
              errors = errors,
              maskAllSetValues = maskAllSetValues,
              bitMasks = bitMasks,
              components = components,
            )
            +irCall(moshiSymbols.jsonReader.getSimpleFunction("endObject")!!).apply {
              arguments[0] = irGet(readerParam)
            }

            for (input in components.filterIsInstance<PropertyComponent>()) {
              val property = input.property
              val nullInstance =
                if (!property.isTransientOrIgnored && property.isRequired) {
                  nullUnderlyingInstanceOrNull(property)
                } else {
                  null
                }
              if (nullInstance != null) {
                // Moshi leaves a null value out of the JSON by default, and a JSON null is the
                // bare form of an inline value class instance whose underlying value is null. So
                // an absent value reads as that instance, like an absent nullable property reads
                // as null.
                +irIfThen(
                  condition = irEqualsNull(irGet(localVars.getValue(property.localName))),
                  thenPart = irSet(localVars.getValue(property.localName), nullInstance),
                )
              } else if (!property.isTransientOrIgnored && property.isRequired) {
                // Note we check if we've reported an error about a local var to avoid domino
                // error reporting
                // Otherwise an unexpected null prop could then get reported as missing too
                val compositeCondition =
                  irAnd(
                    pluginContext,
                    irNot(irGet(localVars.getValue(property.localHasErrorName))),
                    irEqualsNull(irGet(localVars.getValue(property.localName))),
                  )
                +irIfThen(
                  condition = compositeCondition,
                  thenPart = addError(errors, property, readerParam, "missingProperty"),
                )
              }
            }

            // If any errors were logged, join them into a new message and throw
            +irIfThen(
              condition =
                irNotEquals(
                  irCall(pluginContext.irBuiltIns.setClass.owner.getPropertyGetter("size")!!)
                    .apply { arguments[0] = irGet(errors) },
                  irInt(0),
                ),
              thenPart =
                irThrow(
                  irCall(moshiSymbols.jsonDataExceptionStringConstructor).apply {
                    arguments[0] =
                      irCall(moshiSymbols.iterableJoinToString).apply {
                        arguments[0] = irGet(errors)
                        arguments[1] = irString("\n")
                      }
                  }
                ),
            )

            val standardConstructor = target.constructor.irConstructor.symbol

            val constructorInvocationExpression =
              if (useDefaultsConstructor) {
                // Only inline value classes compile to a static constructor-impl function with no
                // synthetic defaults constructor. Full value classes compile to regular JVM
                // classes and use the regular defaults constructor path below.
                if (target.irClass.isInlineValueClass) {
                  // Inline value class with defaults - use conditional constructor invocation
                  // Inline value classes only have a single parameter, so we can branch on
                  // whether the value was present in the JSON (tracked via bitmask)
                  val parameterComponent =
                    components.filterIsInstance<ParameterComponent>().single()
                  check(parameterComponent is ParameterProperty) {
                    "Value class parameter must be a ParameterProperty"
                  }
                  val property = parameterComponent.property
                  if (property.isTransientOrIgnored) {
                    // A transient or ignored property is never read from the JSON and has no
                    // local variable or mask. Invoke the constructor without arguments, which
                    // uses the default value.
                    irCallTargetConstructor(standardConstructor, generatedTargetType)
                  } else {
                    val localVar = localVars.getValue(property.localName)

                    // Check the bitmask to see if the value was present in the JSON
                    // If the mask is at its all-set value, the value was present
                    val mask = bitMasks[0]
                    val wasPresent = irEquals(irGet(mask), irInt(maskAllSetValues[0]))

                    irIfThenElse(
                      type = generatedTargetType,
                      condition = wasPresent,
                      // Value was present - invoke constructor with the value
                      thenPart =
                        irCallTargetConstructor(standardConstructor, generatedTargetType).apply {
                          arguments[0] = irGet(localVar)
                        },
                      // Value was absent - invoke constructor without arguments (uses default)
                      elsePart =
                        irCallTargetConstructor(standardConstructor, generatedTargetType).apply {
                          // Don't set any arguments - this invokes the no-arg constructor
                          // which will use the default value
                        },
                    )
                  }
                } else {
                  // Regular class with defaults - use the defaults constructor approach
                  // We can't get the synthetic constructor from here but we _can_ make a fake
                  // one to compile against
                  val defaultsConstructor =
                    target.constructor.irConstructor
                      .deepCopyWithSymbols(target.irClass)
                      .apply {
                        parent = target.irClass
                        // Mark this as the synthetic defaults constructor. Otherwise the JVM
                        // backend treats a constructor with inline class parameters as hidden and
                        // calls it through an accessor with an extra DefaultConstructorMarker,
                        // which the real defaults constructor does not have.
                        origin = IrDeclarationOrigin.FUNCTION_FOR_DEFAULT_PARAMETER
                        // Type inline class parameters as the real defaults constructor does.
                        // The Kotlin compiler makes a parameter with a default value nullable,
                        // unless the JVM passes it as a primitive. A nullable type can make the
                        // JVM keep the value boxed. For example, a `Label` that wraps a `String?`
                        // is a `String` in the primary constructor and a boxed `Label` here.
                        //
                        // constructorCall passes `null` for an absent nullable parameter. A
                        // primitive has no `null`, so it passes a placeholder for those.
                        for (parameter in parameters) {
                          if (
                            parameter.defaultValue != null &&
                              parameter.type.nonNullInlineClassOrNull() != null &&
                              parameter.type.unboxedPrimitiveType() == null
                          ) {
                            parameter.type = parameter.type.makeNullable()
                          }
                        }
                        repeat(maskCount) {
                          addValueParameter("mask$it", pluginContext.irBuiltIns.intType)
                        }
                        addValueParameter(
                          "marker",
                          irType(
                            ClassId.fromString("kotlin/jvm/internal/DefaultConstructorMarker")
                          ),
                        )
                      }
                      .symbol

                  // If there are any transient/ignored properties they _must_ use the defaults
                  // constructor
                  val hasIgnoredProperties =
                    components
                      .filterIsInstance<ParameterComponent>()
                      .filterIsInstance<PropertyComponent>()
                      .any { it.property.isTransientOrIgnored }

                  if (hasIgnoredProperties) {
                    constructorCall(
                      defaultsConstructor,
                      generatedTargetType,
                      localVars,
                      components,
                      bitMasks,
                      useDefaultsConstructor = true,
                    )
                  } else {
                    // Happy path - all parameters with defaults are set
                    val compositeExpression =
                      bitMasks
                        .withIndex()
                        .asSequence()
                        .map { (index, maskName) ->
                          irEquals(irGet(maskName), irInt(maskAllSetValues[index]))
                        }
                        .joinToIrAnd(this, pluginContext)

                    irIfThenElse(
                      type = generatedTargetType,
                      condition = compositeExpression,
                      // Golden masks - invoke the standard constructor
                      thenPart =
                        constructorCall(
                          standardConstructor,
                          generatedTargetType,
                          localVars,
                          components,
                          bitMasks,
                          useDefaultsConstructor = false,
                        ),
                      // Not all set, invoke the defaults constructor
                      elsePart =
                        constructorCall(
                          defaultsConstructor,
                          generatedTargetType,
                          localVars,
                          components,
                          bitMasks,
                          useDefaultsConstructor = true,
                        ),
                    )
                  }
                }
              } else {
                // Invoke the standard constructor (no defaults or value class without defaults)
                constructorCall(
                  standardConstructor,
                  generatedTargetType,
                  localVars,
                  components,
                  bitMasks,
                  useDefaultsConstructor = false,
                )
              }

            val result =
              irTemporary(
                constructorInvocationExpression,
                nameHint = "result",
                irType = generatedTargetType,
              )

            // Assign properties not present in the constructor.
            for (property in nonTransientProperties) {
              if (property.hasConstructorParameter) {
                continue // Property already handled.
              }
              val condition =
                if (property.hasLocalIsPresentName) {
                  irGet(localVars.getValue(property.localIsPresentName))
                } else {
                  irNot(irEqualsNull(irGet(localVars.getValue(property.localName))))
                }
              +irIfThen(
                condition,
                irCall(property.target.property.setter!!).apply {
                  arguments[0] = irGet(result)
                  arguments[1] = irGet(localVars.getValue(property.localName))
                },
              )
            }

            +irReturn(irGet(result))
          }
      }
  }

  @OptIn(UnsafeDuringIrConstructionAPI::class)
  private fun IrBuilderWithScope.buildWhileHasNextLoop(
    fieldsHolder: IrValueParameter,
    optionsField: IrField,
    readerParam: IrValueParameter,
    adapterProperties: Map<DelegateKey, IrField>,
    localVars: Map<String, IrVariable>,
    errors: IrVariable,
    maskAllSetValues: IntArray,
    bitMasks: List<IrVariable>,
    components: List<FromJsonComponent>,
  ) =
    irWhile().apply {
      condition =
        irCall(moshiSymbols.jsonReader.getSimpleFunction("hasNext")!!).apply {
          arguments[0] = irGet(readerParam)
        }
      body = irBlock {
        val nextName =
          irTemporary(
            irCall(moshiSymbols.jsonReader.getSimpleFunction("selectName")!!).apply {
              arguments[0] = irGet(readerParam)
              arguments[1] = irGetField(irGet(fieldsHolder), optionsField)
            },
            nameHint = "nextName",
          )

        // We track property index and mask index separately, because mask index is
        // based on _all_
        // constructor arguments, while property index is only based on the index
        // passed into
        // JsonReader.Options.
        var propertyIndex = 0

        //
        // Track important indices for masks. Masks generally increment with each
        // parameter (including
        // transient).
        //
        // Mask name index is an index into the maskNames array we initialized
        // above.
        //
        // Once the maskIndex reaches 32, we've filled up that mask and have to move
        // to the next mask
        // name. Reset the maskIndex relative to here and continue incrementing.
        //
        var maskIndex = 0
        var maskNameIndex = 0
        val updateMaskIndexes = {
          maskIndex++
          if (maskIndex == 32) {
            // Move to the next mask
            maskIndex = 0
            maskNameIndex++
          }
        }

        val branches = buildList {
          for (input in components) {
            if (
              input is ParameterOnly ||
                (input is ParameterProperty && input.property.isTransientOrIgnored)
            ) {
              updateMaskIndexes()
              continue
            } else if (input is PropertyOnly && input.property.isTransientOrIgnored) {
              continue
            }

            // We've removed all parameter-only types by this point
            val property = (input as PropertyComponent).property

            // Proceed as usual
            add(
              irBranch(
                irEquals(irGet(nextName), irInt(propertyIndex)),
                result =
                  irBlock {
                    val result =
                      irTemporary(
                        irCall(
                            moshiSymbols.jsonAdapter.getSimpleFunction("fromJson")!!,
                            type = property.target.type.makeNullable(),
                          )
                          .apply {
                            arguments[0] =
                              irGetField(
                                irGet(fieldsHolder),
                                adapterProperties.getValue(property.delegateKey),
                              )
                            arguments[1] = irGet(readerParam)
                          }
                      )
                    val setVarExpression =
                      irSet(localVars.getValue(property.localName), irGet(result))
                    val nullInstance =
                      if (property.delegateKey.nullable) {
                        null
                      } else {
                        nullUnderlyingInstanceOrNull(property)
                      }
                    if (nullInstance != null) {
                      // A JSON null is the bare form of an inline value class instance whose
                      // underlying value is null.
                      val boxedType = property.target.type.makeNullable()
                      +irSet(
                        localVars.getValue(property.localName),
                        irIfThenElse(
                          type = boxedType,
                          condition = irEqualsNull(irGet(result)),
                          thenPart = nullInstance,
                          elsePart = irGet(result),
                        ),
                      )
                    } else if (!property.delegateKey.nullable) {
                      // Check for unexpected nulls
                      +irIfThenElse(
                        type = pluginContext.irBuiltIns.unitType,
                        condition = irEqualsNull(irGet(result)),
                        thenPart =
                          irBlock {
                            // Mark this property as having an error
                            // so we don't double report later
                            // TODO maybe we should move this into
                            //  addError for future?
                            +irSet(localVars.getValue(property.localHasErrorName), irBoolean(true))
                            +addError(errors, property, readerParam, "unexpectedNull")
                          },
                        elsePart = setVarExpression,
                      )
                    } else {
                      +setVarExpression
                    }

                    if (property.hasLocalIsPresentName) {
                      // Presence tracker for a mutable property
                      +irSet(localVars.getValue(property.localIsPresentName), irBoolean(true))
                    }
                    if (property.hasConstructorDefault) {
                      // Track our mask index
                      val inverted = (1 shl maskIndex).inv()
                      if (input is ParameterComponent && input.parameter.hasDefault) {
                        maskAllSetValues[maskNameIndex] =
                          maskAllSetValues[maskNameIndex] and inverted
                      }
                      // bitMask[i] = bitMask[i] and inverted
                      val and =
                        irBinOp(
                          pluginContext,
                          OperatorNameConventions.AND,
                          irGet(bitMasks[maskNameIndex]),
                          irInt(inverted),
                        )
                      +irSet(bitMasks[maskNameIndex].symbol, and)
                    }
                  },
              )
            )
            propertyIndex++
            updateMaskIndexes()
          }
          // final else/-1
          add(
            irBranch(
              irEquals(irGet(nextName), irInt(-1)),
              result =
                irBlock {
                  +irCall(moshiSymbols.jsonReader.getSimpleFunction("skipName")!!).apply {
                    arguments[0] = irGet(readerParam)
                  }
                  +irCall(moshiSymbols.jsonReader.getSimpleFunction("skipValue")!!).apply {
                    arguments[0] = irGet(readerParam)
                  }
                },
            )
          )
          // TODO merge this and the -1? Throw an error?
          add(irElseBranch(irBlock {}))
        }
        +irWhen(pluginContext.irBuiltIns.intType, branches)
      }
    }

  // TODO currently this creates an exception and just steals its message,
  //  would be nice if we had a separate utility? Not a big deal regardless
  //  since we're gonna error at the end anyway
  @OptIn(UnsafeDuringIrConstructionAPI::class)
  private fun IrBuilderWithScope.addError(
    errors: IrVariable,
    property: PropertyGenerator,
    readerParam: IrValueParameter,
    moshiUtilFunction: String,
  ) =
    irSet(
      errors,
      irCall(
          moshiSymbols.setPlus,
          type = pluginContext.irBuiltIns.setClass.typeWith(pluginContext.irBuiltIns.stringType),
          typeArguments = listOf(pluginContext.irBuiltIns.stringType),
        )
        .apply {
          arguments[0] = irGet(errors)
          arguments[1] =
            irCall(pluginContext.irBuiltIns.throwableClass.getPropertyGetter("message")!!).apply {
              arguments[0] =
                irCall(moshiSymbols.moshiUtil.getSimpleFunction(moshiUtilFunction)!!).apply {
                  arguments[0] = irString(property.localName)
                  arguments[1] = irString(property.jsonName)
                  arguments[2] = irGet(readerParam)
                }
            }
        },
    )

  /**
   * Returns [nullUnderlyingInstance] for the type of [property], or null if the property has JSON
   * qualifiers. A qualified property has a custom adapter, so its JSON form is not the bare form.
   */
  private fun IrBuilderWithScope.nullUnderlyingInstanceOrNull(
    property: PropertyGenerator
  ): IrExpression? {
    if (property.delegateKey.hasJsonQualifiers) {
      return null
    }
    return nullUnderlyingInstance(property.target.type)
  }

  /**
   * Returns an expression that creates an instance of the inline value class [type] whose
   * underlying value is `null`, or null if [type] has no such instance or this generator cannot
   * create it.
   *
   * With [inlineValueClasses], an inline value class with a `null` underlying value is written as a
   * JSON `null`. Adapters from `Moshi` are null-safe and read that back as a `null` reference, so
   * the code that reads a non-null property replaces it with this instance. This matches
   * kotlinx.serialization, which reads `null` for a non-null `Label` property as `Label(null)`.
   *
   * `JsonWriter` leaves null values out by default, so a required property also gets this instance
   * if the JSON has no value for it.
   *
   * This returns null for a class with a private primary constructor and for an `internal` one in
   * another module, because the generated adapter cannot call it. It also returns null for a class
   * that is written as an object because its underlying property is transient or ignored.
   *
   * Callers must not use this for a property with JSON qualifiers. See
   * [nullUnderlyingInstanceOrNull].
   */
  @OptIn(UnsafeDuringIrConstructionAPI::class)
  private fun IrBuilderWithScope.nullUnderlyingInstance(type: IrType): IrExpression? {
    if (!inlineValueClasses) {
      return null
    }
    val irClass = type.nonNullInlineClassOrNull() ?: return null
    val constructor = irClass.primaryConstructor ?: return null
    if (!constructor.isCallableFromGeneratedAdapter(irClass)) {
      return null
    }
    if (irClass.hasIgnoredUnderlyingProperty(constructor)) {
      // The class is written as an object, so a JSON `null` does not stand for an instance of it.
      return null
    }
    val classTypeArguments = (type as? IrSimpleType)?.arguments.orEmpty()
    val declaredUnderlyingType = irClass.inlineClassUnderlyingType ?: return null
    // A type parameter is replaced with the type argument of this use of the class.
    val typeParameterIndex =
      irClass.typeParameters.indexOfFirst { it.symbol == declaredUnderlyingType.classifierOrNull }
    val underlyingValue =
      if (declaredUnderlyingType.isMarkedNullable()) {
        irNull()
      } else if (typeParameterIndex != -1) {
        if (declaredUnderlyingType.isDefinitelyNotNull()) {
          // `T & Any` can't hold `null`, even if the type argument is nullable.
          return null
        }
        // A star projection has no type, so it is not known if it can hold `null`.
        val typeArgument =
          classTypeArguments.getOrNull(typeParameterIndex)?.typeOrNull ?: return null
        if (typeArgument.isMarkedNullable()) {
          irNull()
        } else {
          // The type argument can be an inline value class, like the `Label` in `Box<Label>`.
          nullUnderlyingInstance(typeArgument) ?: return null
        }
      } else if ((declaredUnderlyingType as? IrSimpleType)?.arguments.isNullOrEmpty()) {
        // An inline value class that wraps another one, like `Outer(val label: Label)`.
        nullUnderlyingInstance(declaredUnderlyingType) ?: return null
      } else {
        // The underlying type has type arguments, like the `Box<T>` in `Outer<T>(val box: Box<T>)`.
        // Those are not resolved here.
        return null
      }
    return irCall(constructor.symbol, type).apply {
      classTypeArguments.forEachIndexed { i, argument ->
        // The JVM inline class lowering fails on a constructor call with a missing type argument,
        // so a star projection gets the upper bound of its type parameter.
        typeArguments[i] =
          argument.typeOrNull
            ?: irClass.typeParameters[i].superTypes.firstOrNull()
            ?: pluginContext.irBuiltIns.anyNType
      }
      arguments[0] = underlyingValue
    }
  }

  /**
   * Calls a constructor of the target class with the class type arguments of [targetType]. The JVM
   * inline class lowering fails on a call to a generic inline value class constructor that has no
   * type arguments.
   */
  private fun IrBuilderWithScope.irCallTargetConstructor(
    constructor: IrConstructorSymbol,
    targetType: IrType,
  ) =
    irCall(constructor, targetType).apply {
      (targetType as? IrSimpleType)?.arguments?.forEachIndexed { i, argument ->
        argument.typeOrNull?.let { typeArguments[i] = it }
      }
    }

  private fun IrBuilderWithScope.constructorCall(
    constructor: IrConstructorSymbol,
    targetType: IrType,
    localVars: Map<String, IrVariable>,
    components: List<FromJsonComponent>,
    bitMasks: List<IrVariable>,
    useDefaultsConstructor: Boolean,
  ) =
    irCallTargetConstructor(constructor, targetType).apply {
      var lastIndex = 0
      for (input in components.filterIsInstance<ParameterComponent>()) {
        lastIndex = input.parameter.index
        if (useDefaultsConstructor) {
          // An inline class parameter that the JVM passes as a primitive has no `null` to stand
          // for an absent value. Pass a zero of that primitive instead. The mask tells the
          // defaults constructor to ignore it. The reinterpret cast gives the zero the
          // parameter's type without boxing it. The compiler uses its `unsafeCoerce` intrinsic
          // for this, which is not available to compiler plugins.
          val placeholder =
            input.type.unboxedPrimitiveType()?.let { primitive ->
              irReinterpretCast(defaultPrimitiveValue(primitive, pluginContext), input.type)
            }
          if (
            input is ParameterOnly ||
              (input is ParameterProperty && input.property.isTransientOrIgnored)
          ) {
            // We have to use the default primitive for the available type in
            // order for invokeDefaultConstructor to properly invoke it. Just
            // using "null" isn't safe because the transient type may be a
            // primitive type.
            arguments[input.parameter.index] =
              placeholder ?: defaultPrimitiveValue(input.type, pluginContext)
          } else {
            val local = localVars.getValue((input as ParameterProperty).property.localName)
            arguments[input.parameter.index] =
              if (placeholder != null) {
                irIfThenElse(
                  type = input.type,
                  condition = irEqualsNull(irGet(local)),
                  thenPart = placeholder,
                  elsePart = irImplicitCast(irGet(local), input.type),
                )
              } else {
                irGet(local)
              }
          }
        } else if (input !is ParameterOnly) {
          val property = (input as ParameterProperty).property
          arguments[input.parameter.index] = irGet(localVars.getValue(property.localName))
        }
      }

      if (useDefaultsConstructor) {
        // Add the masks and a null instance for the trailing default marker
        // instance
        for (mask in bitMasks) {
          arguments[++lastIndex] = irGet(mask)
        }
        // DefaultConstructorMarker
        arguments[++lastIndex] = irNull()
      }
    }
}

private interface PropertyComponent {
  val property: PropertyGenerator
  val type: IrType
}

private interface ParameterComponent {
  val parameter: TargetParameter
  val type: IrType
}

/**
 * Type hierarchy for describing fromJson() components. Specifically - parameters, properties, and
 * parameter properties. All three of these scenarios participate in fromJson() parsing.
 */
private sealed class FromJsonComponent {

  abstract val type: IrType

  data class ParameterOnly(override val parameter: TargetParameter) :
    FromJsonComponent(), ParameterComponent {
    override val type: IrType = parameter.type
  }

  data class PropertyOnly(override val property: PropertyGenerator) :
    FromJsonComponent(), PropertyComponent {
    override val type: IrType = property.target.type
  }

  data class ParameterProperty(
    override val parameter: TargetParameter,
    override val property: PropertyGenerator,
  ) : FromJsonComponent(), ParameterComponent, PropertyComponent {
    override val type: IrType = parameter.type
  }
}
