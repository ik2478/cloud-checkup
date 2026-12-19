plugins {
    // Downloads the JDK in the toolchain below if it isn't installed
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "cloud-checkup"

include("agent", "tools")
