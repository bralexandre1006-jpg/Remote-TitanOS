import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.1"
}

val vc = (System.getenv("VERSION_CODE") ?: "1").toInt()

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

sourceSets["main"].kotlin.srcDir("build/gen/kotlin")
sourceSets["main"].resources.srcDir("build/gen/resources")

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.8.1")
    implementation("org.eclipse.paho:org.eclipse.paho.mqttv5.client:1.2.5")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.json:json:20240303")
}

compose.desktop {
    application {
        mainClass = "be.titanremote.app.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Exe)
            packageName = "Philips"
            packageVersion = "1.0.$vc"
            includeAllModules = true
            windows {
                iconFile.set(project.file("icon.ico"))
                shortcut = true
                menu = true
                perUserInstall = true
                dirChooser = false
                upgradeUuid = "6f0d3c8e-4b1a-4f7e-9a51-2c7d0b8e5a11"
            }
        }
    }
}
