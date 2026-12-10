plugins { id("net.neoforged.moddev") }

base { archivesName.set("yoichat-neoforge-${property("minecraft_version")}") }

repositories {
    maven("https://maven.architectury.dev/") { content { includeGroup("dev.architectury") } }
    mavenCentral()
}

providers.environmentVariable("YOICHAT_NEOFORGE_MAVEN").orNull?.let { base ->
    repositories.withType<MavenArtifactRepository>().configureEach {
        if (url.host == "maven.neoforged.net") url = uri(base + url.path)
    }
}

neoForge {
    version = project.property("neoforge_version").toString()
    runs {
        register("client") {
            client()
            gameDirectory.set(layout.projectDirectory.dir("runs/client"))
        }
        register("server") {
            server()
            programArgument("--nogui")
            gameDirectory.set(layout.projectDirectory.dir("runs/server"))
        }
    }
    mods {
        register("yoichat") {
            sourceSet(sourceSets.main.get())
            sourceSet(project(":common").sourceSets.main.get())
        }
    }
}

dependencies {
    implementation(project(":common"))
    implementation("dev.architectury:architectury-neoforge:${property("architectury_version")}")
}

tasks.processResources {
    inputs.property("version", project.version)
    filesMatching("META-INF/neoforge.mods.toml") { expand("version" to project.version) }
}
