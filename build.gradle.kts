plugins {
    java
    `java-library`
    `maven-publish`
}

val publishedModules = listOf("mod", "plugin")

allprojects {
    group = "dev.matswuuu.message"
    version = "1.0.0-SNAPSHOT"
}

subprojects {
    apply {
        plugin("java")
        plugin("java-library")
        plugin("maven-publish")
    }

    repositories {
        mavenLocal()
        mavenCentral()
        maven {
            url = uri("https://repo.c7x.dev/repository/maven-public")
            credentials {
                username = getValue("REPO_USERNAME")
                password = getValue("REPO_PASSWORD")
            }
        }
    }

    dependencies {
        compileOnly("org.projectlombok:lombok:1.18.46")
        annotationProcessor("org.projectlombok:lombok:1.18.46")
    }

    tasks {
        compileJava {
            options.compilerArgs.add("-Xlint:-options")
        }

        publishing {
            publications {
                create<MavenPublication>("project") {
                    from(project.components["java"])
                }
            }
            repositories {
                mavenLocal()
                maven {
                    val repo = if (version.toString().contains("SNAPSHOT")) "maven-snapshots" else "maven-releases"
                    url = uri("https://repo.c7x.dev/repository/$repo")
                    name = "c7x-releases"
                    credentials {
                        username = getValue("REPO_USERNAME")
                        password = getValue("REPO_PASSWORD")
                    }
                }
            }
        }
    }
}

fun getValue(key: String): String {
    return providers.gradleProperty(key)
        .map { it.split(",") }.get()
        .firstNotNullOfOrNull {
                key -> System.getenv(key) ?: findProperty(key) as? String
        } ?: throw IllegalArgumentException("Value not found for keys: keys")
}

tasks {
    register("publishModulesToMavenLocal") {
        group = "publishing"
        description = "Publishes modules to Maven Local."
        dependsOn(publishedModules.map { ":$it:publishToMavenLocal" })
    }
    register("publishModules") {
        group = "publishing"
        description = "Publishes modules to all configured repositories."
        dependsOn(publishedModules.map { ":$it:publish" })
    }
}
