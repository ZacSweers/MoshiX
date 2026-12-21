// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
plugins {
  alias(libs.plugins.kotlinJvm)
  alias(libs.plugins.moshix)
}

kotlin.compilerOptions.optIn.add("kotlin.ExperimentalStdlibApi")

// Multi-property value classes are experimental in Kotlin 2.5.
kotlin.compilerOptions.freeCompilerArgs.add("-Xfull-value-classes")

// This project tests the adapters that moshi-ir generates with inlineValueClasses turned off. The
// option applies to a whole compilation, so these tests cannot live in
// :moshi-ir:moshi-kotlin-tests.
moshi {
  enableSealed.set(true)
  inlineValueClasses.set(false)
}

dependencies {
  testImplementation(libs.moshi.adapters)
  testImplementation("junit:junit:4.13.2")
  testImplementation("com.google.truth:truth:1.4.5")
}

configurations.configureEach {
  resolutionStrategy.dependencySubstitution {
    substitute(module("dev.zacsweers.moshix:moshi-compiler-plugin"))
      .using(project(":moshi-ir:moshi-compiler-plugin"))
    substitute(module("dev.zacsweers.moshix:moshi-sealed-runtime"))
      .using(project(":moshi-sealed:runtime"))
    substitute(module("dev.zacsweers.moshix:moshix-runtime")).using(project(":moshix-runtime"))
  }
}
