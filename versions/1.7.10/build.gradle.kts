
plugins {
    id("com.gtnewhorizons.gtnhconvention")
}

tasks.named<Test>("test") {
    useJUnitPlatform()
}

tasks.register<JavaExec>("storageBenchmark") {
    group = "verification"
    description = "Runs the hand-started storage speed benchmark"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("io.github.miguelsilvaporto.sccport.vault.StorageBenchmark")
}
