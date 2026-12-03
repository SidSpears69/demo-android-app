buildscript {
    dependencies {
        // AGP 9.5's default Kotlin Gradle plugin calls the deprecated Configuration.setVisible API.
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
    }
}

plugins {
    id("com.android.application") version "9.5.3" apply false
}
