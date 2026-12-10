plugins { id("net.fabricmc.fabric-loom") }

base { archivesName.set("yoichat-fabric-${property("minecraft_version")}") }

repositories {
    maven("https://maven.terraformersmc.com/releases/") { content { includeGroup("com.terraformersmc") } }
    maven("https://maven.architectury.dev/") { content { includeGroup("dev.architectury") } }
    mavenCentral()
}

dependencies {
    compileOnly("com.terraformersmc:modmenu:21.0.3") { isTransitive = false }
    minecraft("com.mojang:minecraft:${property("minecraft_version")}")
    implementation("net.fabricmc:fabric-loader:${property("fabric_loader_version")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${property("fabric_api_version")}")
    implementation("dev.architectury:architectury-fabric:${property("architectury_version")}")
    implementation(project(":common"))
}

loom {
    runs {
        configureEach {
            runDirectory.set(layout.projectDirectory.dir("runs/$name"))
            generateRunConfig.set(true)
        }
    }
}

tasks.processResources {
    from(rootProject.file("common/src/main/resources")) { include("assets/**") }
    inputs.property("version", project.version)
    filesMatching("fabric.mod.json") { expand("version" to project.version) }
}
