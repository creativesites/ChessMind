import org.apache.tools.ant.taskdefs.condition.Os

plugins {
    alias(libs.plugins.chessmind.android.library)
    alias(libs.plugins.chessmind.android.hilt)
}

android { namespace = "app.chessmind.core.engine" }

dependencies {
    api(libs.chessmind.chess)
    implementation(project(":core:common"))
}

// Stockfish binaries and the NNUE net are build outputs, not sources (stockfish/build-stockfish.sh). They are built
// once per checkout. Without them the app still runs; matches show "engine unavailable".
val stockfishOutputs: List<File> = listOf(
    "src/main/jniLibs/arm64-v8a/libstockfish.so",
    "src/main/jniLibs/armeabi-v7a/libstockfish.so",
    "src/main/jniLibs/x86_64/libstockfish.so",
).map { layout.projectDirectory.file(it).asFile }
val skipStockfish: Boolean = providers.gradleProperty("skipStockfish").isPresent || Os.isFamily(Os.FAMILY_WINDOWS)
val buildStockfish by tasks.registering(Exec::class) {
    description = "Builds Stockfish for Android and fetches its NNUE network (once)."
    group = "build"
    workingDir = layout.projectDirectory.asFile
    commandLine("bash", "stockfish/build-stockfish.sh")
    val sdk = providers.environmentVariable("ANDROID_HOME").orElse(providers.environmentVariable("ANDROID_SDK_ROOT"))
    if (sdk.isPresent) environment("ANDROID_HOME", sdk.get())
    val outputs = stockfishOutputs
    val skip = skipStockfish
    onlyIf("Stockfish outputs missing and a POSIX shell is available") { !skip && outputs.any { !it.exists() } }
}
tasks.named("preBuild") { dependsOn(buildStockfish) }
