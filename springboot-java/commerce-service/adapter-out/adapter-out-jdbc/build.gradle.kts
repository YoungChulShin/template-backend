plugins {
    java
}

val servicePath = requireNotNull(parent?.parent).path.removeSuffix(":")

dependencies {
    implementation(project("${servicePath}:application"))
    implementation(platform("org.springframework.boot:spring-boot-dependencies:4.2.0"))
    implementation("org.springframework.boot:spring-boot-starter-data-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    runtimeOnly("org.flywaydb:flyway-mysql")
    runtimeOnly("com.mysql:mysql-connector-j")

    testImplementation("org.springframework.boot:spring-boot-starter-data-jdbc-test")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-mysql")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    // UTC가 아닌 시간대에서 실행해 일시 변환이 JVM 시간대에 의존하지 않는지 검증한다.
    jvmArgs("-Duser.timezone=Asia/Seoul")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

// 캐시 키에서 메서드 파라미터 이름을 쓴다.
tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.add("-parameters")
}
