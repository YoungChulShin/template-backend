plugins {
    java
}

dependencies {
    implementation(platform("org.springframework.boot:spring-boot-dependencies:4.2.0"))
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.springframework:spring-web")
    implementation("io.github.resilience4j:resilience4j-spring-boot4:2.4.0")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}
