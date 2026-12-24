// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
plugins {
  kotlin("jvm")
  id("com.google.devtools.ksp")
  id("com.vanniktech.maven.publish")
}

tasks.compileTestKotlin {
  compilerOptions {
    optIn.add("kotlin.ExperimentalStdlibApi")
    // Multi-property value classes are experimental in Kotlin 2.5.
    freeCompilerArgs.add("-Xfull-value-classes")
  }
}

dependencies {
  api(libs.moshi)
  implementation(libs.kotlin.metadata)

  kspTest(libs.moshi.codegen)
  testImplementation(libs.assertj)
  testImplementation(libs.junit)
  testImplementation(libs.truth)
  testImplementation(project(":moshi-sealed:metadata-reflect"))
  testImplementation(project(":moshi-sealed:runtime"))
}
