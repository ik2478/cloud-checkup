plugins {
    alias(libs.plugins.spring.boot) apply false
    alias(libs.plugins.spring.dependency.management) apply false
}

subprojects {
    group = "dev.ikbuilds.cloudcheckup"
    version = "0.1.0"

    repositories {
        mavenCentral()
    }
}
