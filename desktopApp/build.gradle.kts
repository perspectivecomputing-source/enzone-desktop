import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

kotlin {
    jvm {}
    sourceSets {
        jvmMain.dependencies {
            implementation(libs.bundles.compose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.coroutines.swing)
            implementation(libs.kotlinx.collections.immutable)
            implementation(compose.desktop.currentOs) {
                exclude(group = "org.jetbrains.compose.material", module = "material")
            }
            implementation(compose.materialIconsExtended)
            implementation(project(":shared"))
            implementation(project(":library"))

            // HTTP / JSON (also transitively from library, but explicit for desktop host)
            implementation(libs.nicehttp)
            implementation("com.squareup.okhttp3:okhttp:4.12.0")
            implementation(libs.jackson.module.kotlin)

            // DEX → JVM for CloudStream .cs3 plugins
            implementation("de.femtopedia.dex2jar:dex-tools:2.4.35")

            // Desktop WebView substitute for Cloudflare / JS plugins
            implementation("com.microsoft.playwright:playwright:1.49.0")

            // Android AES-GCM substitute
            implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")

            // Image loading for posters
            implementation(libs.coil.compose)
            implementation(libs.coil.network.okhttp)

            // In-app video player (LibVLC via vlcj; Callback rendering works on macOS)
            implementation("uk.co.caprica:vlcj:4.10.1")
            implementation("net.java.dev.jna:jna:5.14.0")
            implementation("net.java.dev.jna:jna-platform:5.14.0")
        }
        jvmTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

val macFullscreenOpens = listOf(
    "--enable-native-access=ALL-UNNAMED",
    // Real macOS Spaces fullscreen (green traffic light) needs EAWT on JDK 17+.
    "--add-opens=java.desktop/com.apple.eawt=ALL-UNNAMED",
    "--add-opens=java.desktop/com.apple.eawt.event=ALL-UNNAMED",
)

tasks.withType<JavaExec> {
    jvmArgs(macFullscreenOpens)
}

compose.desktop {
    application {
        mainClass = "com.lagradost.cloudstream3.desktop.MainKt"
        jvmArgs += macFullscreenOpens
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "Enzone"
            packageVersion = "1.0.3"
            description = "Enzone — extension-based media player for macOS"
            vendor = "Enzone"
            copyright = "GPL-3.0"
            includeAllModules = true

            val iconsRoot = project.file("src/desktop-icons")
            macOS {
                bundleID = "com.arish.enzone.desktop"
                dockName = "Enzone"
                iconFile.set(iconsRoot.resolve("icon-mac.icns"))
            }
            windows {
                iconFile.set(iconsRoot.resolve("icon-windows.ico"))
            }
            linux {
                iconFile.set(iconsRoot.resolve("icon-linux.png"))
            }
            appResourcesRootDir.set(layout.buildDirectory.dir("app-resources"))
        }
    }
}

val prepareTouchIdHelper = tasks.register<Exec>("prepareTouchIdHelper") {
    val resources = layout.buildDirectory.dir("app-resources")
    inputs.files(
        "native/TouchIdPrompt.swift",
        "native/EnzoneTouchId-Info.plist",
        "native/build-touchid.sh",
    )
    outputs.dir(resources)
    commandLine("bash", "native/build-touchid.sh", resources.get().asFile.absolutePath)
}

// Packaging copies the helper into the app without its execute bit, and MacTouchId runs it from
// the packaged resources folder. This Exec task restores the bit after createDistributable.
val packagedTouchIdHelper = layout.buildDirectory.dir(
    "compose/binaries/main/app/Enzone.app/Contents/app/resources/EnzoneTouchId.app/Contents/MacOS"
).get().asFile.resolve("EnzoneTouchId").absolutePath
val restoreTouchIdHelperMode = tasks.register<Exec>("restoreTouchIdHelperMode") {
    commandLine("sh", "-c", "[ -f '$packagedTouchIdHelper' ] && chmod +x '$packagedTouchIdHelper' || true")
}
tasks.matching { it.name == "createDistributable" }.configureEach {
    finalizedBy(restoreTouchIdHelperMode)
}

tasks.configureEach {
    if (name in setOf(
            "prepareAppResources",
            "run",
            "createDistributable",
            "createReleaseDistributable",
            "packageDistributionForCurrentOS",
            "packageDmg",
        )
    ) {
        dependsOn(prepareTouchIdHelper)
    }
}
