plugins {
    base
}

subprojects {
    plugins.withType<JavaPlugin> {
        extensions.configure<JavaPluginExtension> {
            toolchain.languageVersion.set(JavaLanguageVersion.of(25))
        }
        tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }
    }
}

configure(listOf(project(":fabric"), project(":neoforge"))) {
    val shared = evaluationDependsOn(":common")
    tasks.withType<JavaExec>().matching { it.name == "runServer" }.configureEach {
        standardInput = System.`in`
    }
    plugins.withType<JavaPlugin> {
        extensions.getByType<SourceSetContainer>().named("main") {
            java.srcDir(rootProject.file("common/src/minecraft/java"))
        }
        tasks.named<Jar>("jar") {
            from(shared.extensions.getByType<SourceSetContainer>().named("main").map { it.output }) {
                if (project.path == ":fabric") exclude("assets/**")
            }
        }
    }
}

tasks.assemble { dependsOn(":fabric:assemble", ":neoforge:assemble") }
tasks.check { dependsOn(":common:check", ":fabric:check", ":neoforge:check") }
