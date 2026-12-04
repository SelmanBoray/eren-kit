import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Turne (cihaz bağlama: bağ kimliği, kart, QR tanışma, HPKE zarfları) ayrı bir Gradle modülüdür. Amaç bir derleme
// sınırı: onay kapısının tipleri (OnayliAlici, OnayKaydi ...) `internal` kurucularla korunur ve Kotlin `internal`
// modül sınırında geçerlidir. Uygulama (:app) yalnız bu modülün public yüzeyine erişir; kanıtı SinirTest.
//
// Android kitaplığı: KeystoreKasasi Android API'leri (Context, AndroidKeyStore) ister. Eklentiler kök projenin
// sınıf yolundaki AGP ve Kotlin eklentisinden gelir (sürüm kataloğunda ayrı takma ad yok; çevrimdışı derlenir).
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.eren.ajanda.turne"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        getByName("main").java.srcDirs("src/main/kotlin")
        getByName("test").java.srcDirs("src/test/kotlin")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// Sınır testi (SinirTest) dışarıdan yazılmış küçük Kotlin dosyalarını bu modülün derlenmiş sınıflarına karşı ayrı
// bir süreçte derler ve derlenMEmelerini bekler. Derleyici, Kotlin eklentisinin zaten kullandığı
// `kotlinCompilerClasspath` yapılandırmasından gelir (yeni bağımlılık yok, aynı sürüm).
val kotlinDerleyicisi: FileCollection = configurations.getByName("kotlinCompilerClasspath")

tasks.withType<Test>().configureEach {
    inputs.files(kotlinDerleyicisi).withPropertyName("kotlinDerleyicisi").withNormalizer(ClasspathNormalizer::class.java)
    val derleyici = kotlinDerleyicisi
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-Dturne.kotlin.derleyici=${derleyici.asPath}") })
    maxHeapSize = "1g"
}

dependencies {
    // `/vestiyer` istemcisinin WebSocket'i (`:app` ile aynı katalog sürümü; yeni bağımlılık değil).
    implementation(libs.okhttp)
    testImplementation(libs.junit)
}
