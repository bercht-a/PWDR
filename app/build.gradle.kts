import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.pwdr"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.pwdr"
        minSdk = 29
        targetSdk = 36
        // Standardwerte für lokale Builds. Der Release-Workflow überschreibt sie aus dem Git-Tag (-Ppwdr.versionName, -Ppwdr.versionCode).
        versionCode = (project.findProperty("pwdr.versionCode") as String?)?.toIntOrNull() ?: 19
        versionName = (project.findProperty("pwdr.versionName") as String?) ?: "0.1.0-alpha.19"
    }

    // Schlüssel für Alpha-Versionen: liegt ausserhalb des Repositorys, Angaben in keystore.properties (nicht eingecheckt).
    val keystoreProps = Properties().apply {
        val f = rootProject.file("keystore.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    signingConfigs {
        if (keystoreProps.isNotEmpty()) {
            create("alpha") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfigs.findByName("alpha")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        // Robolectric (Room-Migrationstest) braucht die Android-Ressourcen und Assets im Unit-Test.
        unitTests.isIncludeAndroidResources = true
    }

    // Room-Schemas (eine JSON-Datei je Datenbankversion) für den Migrationstest. Robolectric sieht nur die Assets der
    // App-Variante, deshalb in debug (rund 30 KB in der Debug-APK); die Release-APK enthält sie nicht.
    sourceSets.getByName("debug").assets.directories.add("$projectDir/schemas")
}

ksp {
    // Room schreibt bei jedem Build das Schema der aktuellen Version nach app/schemas (eingecheckt).
    arg("room.schemaLocation", "$projectDir/schemas")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.browser)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.maplibre.android)
    implementation(libs.play.services.location)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth)
    implementation(libs.supabase.postgrest)
    implementation(libs.supabase.realtime)
    implementation(libs.hcaptcha)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.kotlinx.serialization.json)

    testImplementation("org.json:json:20240303")
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
