plugins {
    id("java")
    id("org.jetbrains.kotlin.jvm") version "2.1.0"
    id("org.jetbrains.intellij.platform") version "2.7.1"
}

group = "dev.yact.io"
version = "0.0.1-beta"

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

/// Configure IntelliJ Platform Gradle Plugin
// Read more: https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin.html
dependencies {
    intellijPlatform {
        create("IC", "2024.3")
        testFramework(org.jetbrains.intellij.platform.gradle.TestFrameworkType.Platform)

        // Add necessary plugin dependencies for compilation here, example:
        bundledPlugin("com.intellij.java")
        bundledPlugin("org.jetbrains.kotlin")
    }
}

intellijPlatform {
    pluginConfiguration {
        ideaVersion {
            sinceBuild = "243"
        }

        changeNotes = """
            <h3>0.0.1-beta</h3>
            <ul>
                <li>Gutter navigation for CompositionLocal definitions and references</li>
                <li>Code Vision lenses showing provider/assignment counts</li>
                <li>Color swatches for <code>Color(0x...)</code> theme values</li>
                <li>Go to Theme Assignment action (<code>Ctrl+Shift+G</code>)</li>
                <li>K1 and K2 Kotlin plugin support</li>
            </ul>
        """.trimIndent()
    }
}

tasks {
    // Set the JVM compatibility versions
    withType<JavaCompile> {
        sourceCompatibility = "21"
        targetCompatibility = "21"
    }
}

kotlin {
    explicitApi()
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

tasks {
    signPlugin {
        val keyFile = file("configure/private.pem")
        val certFile = file("configure/chain.crt")

        if (keyFile.exists() && certFile.exists()) {
            privateKeyFile.set(keyFile)
            certificateChainFile.set(certFile)
        }
    }
    verifyPluginSignature {
        val certFile = file("configure/chain.crt")
        if (certFile.exists()) {
            certificateChainFile.set(certFile)
        }
    }
}