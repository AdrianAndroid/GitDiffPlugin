plugins {
    id("java")
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = "com.zhaojian"
version = "1.12.10"

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        // Build against the locally installed Android Studio (2026.2.2 / AI-262)
        // so we never download a separate IDE distribution.
        local("/Applications/Android Studio.app")
        bundledPlugin("Git4Idea")
    }
}

intellijPlatform {
    pluginConfiguration {
        ideaVersion {
            // One artifact for DevEco Studio 261 and Android Studio 262.
            sinceBuild = "261"
            untilBuild = "262.*"
        }
    }
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = 21
}

tasks {
    buildSearchableOptions {
        enabled = false
    }
}
