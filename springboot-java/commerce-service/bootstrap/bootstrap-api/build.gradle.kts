plugins {
    java
    id("org.springframework.boot") version "4.2.0"
}

dependencies {
    implementation(platform("org.springframework.boot:spring-boot-dependencies:4.2.0"))
    implementation(project(":application"))
    implementation("org.springframework.boot:spring-boot-starter")
    runtimeOnly("org.springframework.boot:spring-boot-starter-webmvc")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}
