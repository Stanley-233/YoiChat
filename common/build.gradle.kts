import java.security.MessageDigest
import java.security.DigestInputStream
import java.io.OutputStream
import java.util.HexFormat

plugins { `java-library` }

repositories { mavenCentral() }

dependencies {
    implementation("org.slf4j:slf4j-api:2.0.17")
    compileOnly("com.google.code.gson:gson:2.14.0")
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test { useJUnitPlatform() }

val nativeSource = rootProject.layout.projectDirectory.dir("native")
val cmakeBuild = nativeSource.dir("build/cmake")
val nativeResources = layout.buildDirectory.dir("generated/nativeResources")
val configureNative = tasks.register<Exec>("configureNative") {
    inputs.file(nativeSource.file("CMakeLists.txt"))
    outputs.file(cmakeBuild.file("CMakeCache.txt"))
    environment("JAVA_HOME", javaToolchains.launcherFor(java.toolchain).get().metadata.installationPath)
    commandLine("cmake", "-S", nativeSource, "-B", cmakeBuild, "-DCMAKE_BUILD_TYPE=Release")
}
val buildNative = tasks.register<Exec>("buildNative") {
    dependsOn(configureNative)
    inputs.files(nativeSource.file("voice.cpp"), nativeSource.file("CMakeLists.txt"))
    outputs.dir(nativeResources)
    commandLine("cmake", "--build", cmakeBuild, "--config", "Release")
    doLast {
        providers.exec {
            commandLine("cmake", "--install", cmakeBuild, "--config", "Release", "--prefix", nativeResources.get())
        }.result.get().assertNormalExitValue()
        nativeResources.get().dir("natives").asFile.listFiles().orEmpty().filter { it.isDirectory }.forEach { bundle ->
            val digest = MessageDigest.getInstance("SHA-256")
            bundle.listFiles().orEmpty().filter { it.name != "bundle-id" }.sortedBy { it.name }.forEach {
                it.inputStream().use { input -> DigestInputStream(input, digest).transferTo(OutputStream.nullOutputStream()) }
            }
            bundle.resolve("bundle-id").writeText(HexFormat.of().formatHex(digest.digest()))
        }
    }
}
// CI assembles both loaders from the native bundles built by this workflow run.
val candidateNatives = providers.gradleProperty("yoichatNativeResources")
sourceSets.main {
    if (candidateNatives.isPresent) resources.srcDir(rootProject.file(candidateNatives.get()))
    else resources.srcDir(buildNative)
}
