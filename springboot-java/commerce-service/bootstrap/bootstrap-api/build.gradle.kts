plugins {
    java
    id("org.springframework.boot") version "4.2.0"
}

val serviceProject = requireNotNull(parent?.parent)
val servicePath = serviceProject.path.removeSuffix(":")
val serviceDir = serviceProject.layout.projectDirectory

dependencies {
    implementation(platform("org.springframework.boot:spring-boot-dependencies:4.2.0"))
    implementation(project("${servicePath}:application"))
    implementation("org.springframework.boot:spring-boot-starter")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.2.1")
    runtimeOnly(project("${servicePath}:adapter-driving:adapter-driving-web-api"))
    runtimeOnly(project("${servicePath}:adapter-driven:adapter-driven-jpa"))
    runtimeOnly(project("${servicePath}:adapter-driven:adapter-driven-redis"))

    testImplementation("com.tngtech.archunit:archunit:1.5.1")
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
    from(serviceDir.file("CHANGELOG.md")) {
        into("api-docs")
    }
}

tasks.register<Exec>("generateApiDocs") {
    group = "documentation"
    description = "실행 중인 상품·주문 서비스의 OpenAPI 명세로 Redoc HTML을 생성한다."

    val baseUrl = providers.gradleProperty("apiDocsBaseUrl").orElse("http://127.0.0.1:18082")
    workingDir(serviceDir.asFile)
    commandLine("sh", serviceDir.file("scripts/build-api-docs.sh").asFile, baseUrl.get())
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}
