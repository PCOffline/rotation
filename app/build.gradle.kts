// Untested Gradle setup for Android Studio. build.sh is the verified build.
import java.util.Properties

plugins { id("com.android.application") version "8.5.0" }

val signing = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.rotation.next"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.rotation.next"
        minSdk = 26
        targetSdk = 33
        versionCode = 9
        versionName = "3.6"
    }
    sourceSets["main"].apply {
        manifest.srcFile("AndroidManifest.xml")
        java.srcDirs("src")
        res.srcDirs("res")
    }
    if (signing.getProperty("storeFile") != null) {
        signingConfigs {
            create("rot") {
                storeFile = file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias", "rotation")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
        buildTypes { getByName("release") { signingConfig = signingConfigs.getByName("rot") } }
    }
}
