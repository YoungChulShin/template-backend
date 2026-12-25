plugins {
    java
}

repositories {
    mavenCentral()
}

val servicePath = requireNotNull(parent?.parent).path.removeSuffix(":")

dependencies {
    implementation(project("${servicePath}:application"))
    val springBootBom = platform("org.springframework.boot:spring-boot-dependencies:4.2.0")
    implementation(springBootBom)
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework:spring-tx")
    implementation("io.micrometer:micrometer-tracing")
    implementation("io.swagger.core.v3:swagger-annotations:3.0.0")
    implementation("org.springdoc:springdoc-openapi-starter-common:3.2.1")

    compileOnly("org.projectlombok:lombok")
    annotationProcessor(springBootBom)
    annotationProcessor("org.projectlombok:lombok")

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}
