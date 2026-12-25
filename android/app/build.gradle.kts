import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val ciBuild = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "com.mocriative.intelligence"
    compileSdk = 36

    defaultConfig {
        // O sufixo ".dev" separa as versões de teste do futuro aplicativo definitivo.
        applicationId = "com.mocriative.intelligence.dev"
        minSdk = 27
        targetSdk = 36
        versionCode = ciBuild
        versionName = "5.0.0-alfa4.$ciBuild"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        System.getenv("MO_KEYSTORE_FILE")?.let { path ->
            create("stable") {
                storeFile = file(path)
                storePassword = System.getenv("MO_KEYSTORE_PASSWORD")
                keyAlias = "mo"
                keyPassword = System.getenv("MO_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Sem a chave estável, usa a de depuração do ambiente. Nenhuma chave fica no repositório.
            signingConfig = signingConfigs.findByName("stable") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = false
        textReport = true
        // Atributos ignorados com segurança em versões antigas; versões de bibliotecas são fixadas; o aplicativo só existe em português.
        disable += setOf("UnusedAttribute", "GradleDependency", "SetTextI18n")
    }

    packaging {
        resources.excludes += setOf("META-INF/*.kotlin_module", "kotlin/**", "DebugProbesKt.bin")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    // O aplicativo usa só o framework Android e a biblioteca padrão do Kotlin (meta de RAM no J2).
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303") // No aparelho, a implementação é a do Android.
    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}
