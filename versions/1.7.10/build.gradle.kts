
plugins {
    id("com.gtnewhorizons.gtnhconvention")
}

tasks.named<Test>("test") {
    useJUnitPlatform()
    val realRecipes = providers.systemProperty("scc.real.recipes")
        .orElse(providers.gradleProperty("scc.real.recipes"))
        .orElse(providers.environmentVariable("SCC_REAL_RECIPES"))
    realRecipes.orNull?.let { systemProperty("scc.real.recipes", it) }
    maxHeapSize = "3g"
    val forwarded = listOf(
        "scc.real.benchmark.count",
        "scc.real.benchmark.seed",
        "scc.real.benchmark.timing"
    )
    for (name in forwarded) {
        providers.systemProperty(name)
            .orElse(providers.gradleProperty(name))
            .orNull
            ?.let { systemProperty(name, it) }
    }
}

tasks.register<JavaExec>("storageBenchmark") {
    group = "verification"
    description = "Runs the hand-started storage speed benchmark"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("io.github.miguelsilvaporto.sccport.vault.StorageBenchmark")
}
