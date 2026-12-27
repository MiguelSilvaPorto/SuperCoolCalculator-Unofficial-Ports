
plugins {
    id("com.gtnewhorizons.gtnhconvention")
}

tasks.named<Test>("test") {
    useJUnitPlatform()
    val realRecipes = providers.systemProperty("scc.real.recipes")
        .orElse(providers.gradleProperty("scc.real.recipes"))
        .orElse(providers.environmentVariable("SCC_REAL_RECIPES"))
    realRecipes.orNull?.let { systemProperty("scc.real.recipes", it) }
}
