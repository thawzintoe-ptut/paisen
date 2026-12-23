import com.android.build.api.artifact.SingleArtifact
import com.ptut.gradle.VerifyBundledResources
import com.ptut.gradle.VerifyNoNetworkDependencies
import com.ptut.gradle.VerifyNoTelemetryUpload
import com.ptut.gradle.moduleCoordinates
import java.io.StringReader
import java.util.Properties

// AGP 9 applies Kotlin itself (android.builtInKotlin), so this module must not declare
// org.jetbrains.kotlin.android or the compose compiler plugin — both are already on the
// classpath and re-requesting them with a version fails resolution.
plugins {
    // By id, not alias: buildSrc already put these on the classpath with a version, and
    // re-requesting a version here fails resolution.
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    // #213: generates the debug build's AppFunctions service and its XML.
    id("com.google.devtools.ksp")
}

val firebaseProperties: Properties = providers.fileContents(rootProject.layout.projectDirectory.file("firebase.properties")).asText
    .map { text -> Properties().apply { load(StringReader(text)) } }
    .orElse(Properties())
    .get()
val linkDomain: String = firebaseProperties.getProperty("linkDomain").orEmpty().ifBlank { "paisen.invalid" }

// Hosting serves the same files on <projectId>.web.app, so links shared before a custom
// linkDomain still open the app.
val hostingDomain: String = firebaseProperties.getProperty("projectId").orEmpty()
    .let { projectId -> if (projectId.isBlank()) linkDomain else "$projectId.web.app" }

// A release tag passes its version as -PpaisenVersionName and -PpaisenVersionCode. Without them,
// every build keeps the values in defaultConfig.
val tagVersionName = providers.gradleProperty("paisenVersionName")
val tagVersionCode = providers.gradleProperty("paisenVersionCode").map(String::toInt)

// The upload key comes from the `release` environment as variables, never on the command line.
// Without PAISEN_UPLOAD_STORE_FILE a release build stays unsigned, as before.
val uploadStoreFile = providers.environmentVariable("PAISEN_UPLOAD_STORE_FILE")
fun uploadSecret(name: String): String =
    providers.environmentVariable(name).orNull ?: error("$name is not set, but PAISEN_UPLOAD_STORE_FILE is")

android {
    namespace = "com.ptut.expense"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.ptut.expense"
        minSdk = libs.versions.androidMinSdk.get().toInt()
        targetSdk = libs.versions.androidTargetSdk.get().toInt()
        versionCode = tagVersionCode.getOrElse(1)
        versionName = tagVersionName.getOrElse("0.1.0")
        // #190: the invite links' host. Without firebase.properties it is a name that never resolves.
        manifestPlaceholders["paisenLinkDomain"] = linkDomain
        manifestPlaceholders["paisenHostingDomain"] = hostingDomain
    }

    signingConfigs {
        if (uploadStoreFile.isPresent) {
            create("upload") {
                storeFile = file(uploadStoreFile.get())
                storePassword = uploadSecret("PAISEN_UPLOAD_STORE_PASSWORD")
                keyAlias = uploadSecret("PAISEN_UPLOAD_KEY_ALIAS")
                keyPassword = uploadSecret("PAISEN_UPLOAD_KEY_PASSWORD")
            }
        }
    }

    buildFeatures {
        compose = true
        // For BuildConfig.DEBUG. It is the one fact common code cannot work out for itself, and
        // it decides whether the graph binds the injectable slip source at all.
        buildConfig = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    // #207: the model goes to Play in the release bundle; an APK from installDebug leaves it out.
    assetPacks += ":assistant_model"

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("upload")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // CI fails on a new lint error. The six findings of 16 Nov 2026 are in the baseline, among them
    // two false positives: MissingClass on the telemetry block, and DataExtractionRules with allowBackup off.
    lint {
        baseline = file("lint-baseline.xml")
    }
}

dependencies {
    implementation(projects.composeApp)
    implementation(libs.androidx.activity.compose)
    // The manifest names TransportBackendDiscovery; ML Kit and Firebase bring it at runtime only.
    compileOnly(libs.datatransport.runtime)

    // #213: Gemini's actions, debug only until Google's Early Access Program says yes. The source
    // and the service live in src/debug, so a release build is unchanged.
    debugImplementation(libs.androidx.appfunctions)
    add("kspDebug", libs.androidx.appfunctions.compiler)
    // LiteRT and appfunctions bring an older Guava with a deserialization bug (Dependabot #81).
    constraints {
        implementation(libs.guava)
    }
}

// The app module gathers every AppFunction into the XML the system indexes.
ksp { arg("appfunctions:aggregateAppFunctions", "true") }

/**
 * NFR-1, per variant, because release is what ships and debug is what everyone runs.
 *
 * Two lifecycle tasks so the hook and the CI job have one stable name each to call, rather than
 * one that changes the day a build type is added.
 */
val verifyNoTelemetryUpload = tasks.register("verifyNoTelemetryUpload") {
    group = "verification"
    description = "Fails when a merged manifest keeps a telemetry upload backend. #191: only shared groups use the network."
}

val verifyNoNetworkDependencies = tasks.register("verifyNoNetworkDependencies") {
    group = "verification"
    description = "Fails when a runtime classpath carries an HTTP client or a telemetry SDK."
}

val verifyBundledResources = tasks.register("verifyBundledResources") {
    group = "verification"
    description = "Fails when a shared composeResources file is missing from an app variant's assets."
}

androidComponents {
    onVariants { variant ->
        val suffix = variant.name.replaceFirstChar(Char::uppercase)

        val telemetry = tasks.register<VerifyNoTelemetryUpload>("verifyNoTelemetryUpload$suffix") {
            group = "verification"
            description = "Fails when the merged ${variant.name} manifest keeps a telemetry upload backend."
            mergedManifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
            receipt.set(layout.buildDirectory.file("reports/verifyNoTelemetryUpload/${variant.name}.txt"))
        }
        verifyNoTelemetryUpload.configure { dependsOn(telemetry) }

        val dependencies = tasks.register<VerifyNoNetworkDependencies>("verifyNoNetworkDependencies$suffix") {
            group = "verification"
            description = "Fails when the ${variant.name} runtime classpath carries an HTTP client."
            val runtime = variant.runtimeConfiguration
            classpaths.put(runtime.name, runtime.moduleCoordinates())
            receipt.set(layout.buildDirectory.file("reports/verifyNoNetworkDependencies/${variant.name}.txt"))
        }
        verifyNoNetworkDependencies.configure { dependsOn(dependencies) }

        // One check per module that keeps composeResources, so a new module's files are checked too.
        val resourceModules = rootProject.subprojects
            .filter { it.file("src/commonMain/composeResources").isDirectory }
            .sortedBy { it.path }
        check(resourceModules.isNotEmpty()) { "verifyBundledResources found no module with composeResources." }
        resourceModules.forEach { module ->
            val name = module.path.split(':').filter(String::isNotEmpty)
                .joinToString("") { it.replaceFirstChar(Char::uppercase) }
            val resources = tasks.register<VerifyBundledResources>("verifyBundledResources$suffix$name") {
                group = "verification"
                description = "Fails when the merged ${variant.name} assets lack a ${module.path} composeResources file."
                resourceRoot.set(module.layout.projectDirectory.dir("src/commonMain/composeResources"))
                mergedAssets.set(variant.artifacts.get(SingleArtifact.ASSETS))
                receipt.set(layout.buildDirectory.file("reports/verifyBundledResources/${variant.name}-$name.txt"))
            }
            verifyBundledResources.configure { dependsOn(resources) }
        }
    }
}

tasks.named("check") { dependsOn(verifyNoTelemetryUpload, verifyNoNetworkDependencies, verifyBundledResources) }
