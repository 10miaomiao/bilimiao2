import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBuildType
import org.jetbrains.kotlin.gradle.plugin.mpp.apple.XCFramework
import java.io.File

plugins {
    alias(libs.plugins.jetbrains.kotlin.multiplatform)
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.jetbrains.kotlin.compose)
}

val appVersionName = rootProject.extra["bilimiaoVersionName"] as String
val appVersionCode = rootProject.extra["bilimiaoVersionCode"] as Int

val generateIosBuildConfig by tasks.registering {
    val outputDir = layout.buildDirectory.dir("generated/buildconfig/iosMain/kotlin")
    inputs.property("versionName", appVersionName)
    inputs.property("versionCode", appVersionCode)
    outputs.dir(outputDir)
    doLast {
        val dir = outputDir.get().asFile
        dir.mkdirs()
        File(dir, "IosBuildConfig.kt").writeText(
            """
            package cn.a10miaomiao.bilimiao.ios

            internal object IosBuildConfig {
                const val VERSION_NAME = "$appVersionName"
                const val VERSION_CODE = ${appVersionCode}L
            }
            """.trimIndent()
        )
    }
}

kotlin {
    val xcf = XCFramework("BilimiaoShared")

    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "BilimiaoShared"
            isStatic = true
            xcf.add(this)
            export(project(":bilimiao-comm"))
            export(project(":bilimiao-compose"))
            if (buildType == NativeBuildType.DEBUG) {
                // x86sim kmp-xcode 对 Debug 也会传 -opt，跳过全程序 LTO 图分析与重型 LLVM 优化以避免 OOM 并加速调试构建
                freeCompilerArgs += listOf(
                    "-Xdisable-phases=GHAPhase,DevirtualizationAnalysis,Devirtualization,EscapeAnalysis,RemoveRedundantCallsToStaticInitializersPhase",
                    "-Xllvm-module-passes=default<O0>",
                    "-Xllvm-lto-passes=default<O0>",
                )
            }
        }
    }

    sourceSets {
        val iosMain by creating {
            dependsOn(commonMain.get())
            kotlin.srcDir(generateIosBuildConfig)
            dependencies {
                api(project(":bilimiao-comm"))
                api(project(":bilimiao-compose"))
                implementation(libs.kodein.di.core)
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.material3)
                implementation(compose.ui)
            }
        }
        val iosArm64Main by getting {
            dependsOn(iosMain)
        }
        val iosSimulatorArm64Main by getting {
            dependsOn(iosMain)
        }
    }
}
