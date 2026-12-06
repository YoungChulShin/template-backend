plugins {
    java
    id("org.springframework.boot") version "4.2.0"
}

dependencies {
    implementation(platform("org.springframework.boot:spring-boot-dependencies:4.2.0"))
    implementation(project(":application"))
    implementation("org.springframework.boot:spring-boot-starter")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.2.1")
    runtimeOnly(project(":adapter-driving:adapter-driving-web-api"))
    runtimeOnly(project(":adapter-driven:adapter-driven-jpa"))
    runtimeOnly(project(":adapter-driven:adapter-driven-redis"))

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-data-redis")
    testImplementation("org.springframework:spring-jdbc")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-mysql")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

tasks.processResources {
    from(rootProject.layout.projectDirectory.file("CHANGELOG.md")) {
        into("api-docs")
    }
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}
