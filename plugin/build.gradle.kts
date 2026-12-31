java {
    withSourcesJar()
    withJavadocJar()
    targetCompatibility = JavaVersion.VERSION_25
    sourceCompatibility = JavaVersion.VERSION_25
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

dependencies {
    compileOnly("tools.jackson.dataformat:jackson-dataformat-yaml:3.1.2")
    compileOnly("tools.jackson.core:jackson-databind:3.1.0")
    compileOnly("tools.jackson.datatype:jackson-datatype-guava:3.1.0")
    compileOnly("org.jetbrains:annotations:26.1.0")
    compileOnly("com.google.code.gson:gson:2.13.2")
    compileOnly("org.apache.commons:commons-lang3:3.20.0")
    compileOnly("gg.cristalix:diamondpaper:1.4.7")
    compileOnly("ru.cristalix.core:bukkit-api:1.15.16")
}