plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.kapt")
}

android {
    namespace = "com.adit.motowatchdog"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.adit.motowatchdog"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0-tahapA"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
    buildFeatures {
        compose = true
    }
    composeOptions {
        // Pasangan terbukti jalan (Jernih, EditorKu, Dokumentasi):
        // Kotlin 1.9.24 + Compose compiler 1.5.14. Jangan ubah salah satu saja.
        kotlinCompilerExtensionVersion = "1.5.14"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.3")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    // Wajib: tema memakai parent Theme.MaterialComponents.DayNight.NoActionBar
    implementation("com.google.android.material:material:1.12.0")
    // DataStore Preferences: simpan saklar Penjaga Aktif/Mati
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    // Room: riwayat kejadian (tabel events), semua lokal di HP
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")
    // Shizuku API: perintah shell tingkat ADB tanpa root (Tahap A hanya BACA: pidof + /proc/<pid>/stat)
    // PENTING: jangan naik ke 13.1.5 — di 13.1.5 Shizuku.newProcess dijadikan private
    // (terverifikasi dari AAR-nya; publik terakhir di 13.1.0). Rencana Shizuku: newProcess
    // dihapus di API 14, jadi Tahap B/C nanti pindah ke UserService (bindUserService).
    implementation("dev.rikka.shizuku:api:13.1.0")
    // Wajib: ShizukuProvider (dideklarasi di AndroidManifest) tinggal di artifact
    // provider, BUKAN di api — tanpa ini aplikasi crash saat start
    // (ClassNotFoundException: rikka.shizuku.ShizukuProvider).
    implementation("dev.rikka.shizuku:provider:13.1.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
