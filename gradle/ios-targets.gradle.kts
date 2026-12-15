// 统一按需为 KMP 模块注册 iOS targets（iosArm64 / iosSimulatorArm64）及共享 iosMain sourceSet。
// 通过 `-Pbilimiao.enableIos=true` 开启，默认关闭以保证日常开发同步速度。
val enableIos = providers.gradleProperty("bilimiao.enableIos").orNull?.toBoolean() == true
extra["bilimiaoEnableIos"] = enableIos

if (enableIos) {
    val kotlinExt = extensions.getByName("kotlin")
    kotlinExt::class.java.getMethod("iosArm64").invoke(kotlinExt)
    kotlinExt::class.java.getMethod("iosSimulatorArm64").invoke(kotlinExt)

    @Suppress("UNCHECKED_CAST")
    val sourceSets = kotlinExt::class.java.getMethod("getSourceSets")
        .invoke(kotlinExt) as NamedDomainObjectContainer<Any>
    val commonMain = sourceSets.getByName("commonMain")
    val iosMain = sourceSets.findByName("iosMain") ?: sourceSets.create("iosMain")
    val dependsOnMethod = iosMain::class.java.methods
        .first { it.name == "dependsOn" && it.parameterCount == 1 }
    dependsOnMethod.invoke(iosMain, commonMain)
    dependsOnMethod.invoke(sourceSets.getByName("iosArm64Main"), iosMain)
    dependsOnMethod.invoke(sourceSets.getByName("iosSimulatorArm64Main"), iosMain)
}
