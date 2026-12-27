plugins {
    java
    id("org.springframework.boot") version "4.2.0"
    id("com.google.cloud.tools.jib") version "3.5.6"
}

val serviceProject = requireNotNull(parent?.parent)
val servicePath = serviceProject.path.removeSuffix(":")
val serviceDir = serviceProject.layout.projectDirectory

dependencies {
    implementation(platform("org.springframework.boot:spring-boot-dependencies:4.2.0"))
    implementation(project("${servicePath}:application"))
    implementation("org.springframework.boot:spring-boot-starter")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-opentelemetry")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.2.1")
    runtimeOnly(project("${servicePath}:support:support-http-client"))
    runtimeOnly(project("${servicePath}:support:support-logging"))
    runtimeOnly(project("${servicePath}:adapter-in:adapter-in-web-api"))
    runtimeOnly(project("${servicePath}:adapter-out:adapter-out-cache-caffeine"))
    runtimeOnly(project("${servicePath}:adapter-out:adapter-out-jdbc"))
    runtimeOnly(project("${servicePath}:adapter-out:adapter-out-msa-http"))
    runtimeOnly(project("${servicePath}:adapter-out:adapter-out-notification-dummy"))
    runtimeOnly(project("${servicePath}:adapter-out:adapter-out-redis"))

    testImplementation("com.tngtech.archunit:archunit:1.5.1")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework:spring-jdbc")
    testImplementation("com.zaxxer:HikariCP")
    testImplementation("org.springframework.data:spring-data-redis")
    testImplementation("org.springframework:spring-tx")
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

jib {
    from {
        image = "eclipse-temurin:25-jre"
        platforms {
            platform {
                os = "linux"
                // 지정하지 않으면 Jib은 항상 amd64 이미지를 만든다.
                architecture = if (System.getProperty("os.arch") == "aarch64") "arm64" else "amd64"
            }
        }
    }
    to {
        image = "template-backend/commerce-service:springboot-java"
    }
    container {
        user = "1000:1000"
        ports = listOf("8080")
        // 기본값은 컨테이너 메모리의 25%만 힙으로 쓴다.
        jvmFlags = listOf("-XX:MaxRAMPercentage=70")
    }
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}
