plugins {
    application
    alias(libs.plugins.jib)
}

group = "net.trollyloki"
version = "1.6.0-dev"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
    mavenLocal() // still needed for jicsit for now
}

dependencies {
    implementation("org.jspecify:jspecify:1.0.1")
    runtimeOnly(libs.logback.classic)

    implementation(libs.jda) {
        exclude(module = "opus-java")
        exclude(module = "tink")
    }
    implementation(libs.jicsit.server)
    implementation(libs.apache.sshd.sftp)
    implementation(libs.jackson.databind)
}

application {
    mainClass = "net.trollyloki.dicsit.Dicsit"
}

tasks.processResources {
    expand("version" to version)
}

jib {
    to {
        image = "trollyloki/dicsit"
        tags = setOf("$version")
    }
    outputPaths {
        val path = layout.buildDirectory.file("dicsit-$version-image").get().asFile.path
        tar = "$path.tar"
        digest = "$path.digest"
        imageId = "$path.id"
        imageJson = "$path.json"
    }
}