plugins {
    java
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spring.dependency.management)
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

dependencyManagement {
    imports {
        mavenBom(libs.spring.ai.bom.get().toString())
        mavenBom(libs.aws.sdk.bom.get().toString())
    }
}

dependencies {
    implementation(libs.spring.ai.starter.mcp.server.webmvc)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.aws.iam)
    implementation(libs.aws.cloudwatchlogs)
    implementation(libs.jackson2.databind)

    testImplementation(libs.spring.boot.starter.test)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}
