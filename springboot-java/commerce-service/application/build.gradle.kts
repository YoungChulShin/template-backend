plugins {
    java
}

dependencies {
    val springBootBom = platform("org.springframework.boot:spring-boot-dependencies:4.2.0")
    implementation(springBootBom)
    // 비동기 실행기 빌더로 가상 스레드와 종료 대기 설정을 이어받는다.
    implementation("org.springframework.boot:spring-boot")
    implementation("org.springframework:spring-context")
    implementation("org.springframework:spring-core")
    implementation("org.springframework:spring-tx")
    implementation("org.springframework.data:spring-data-relational")
    // 도메인은 다른 애그리거트 참조 타입 AggregateReference만 사용한다. 나머지 JDBC API는 ArchUnit이 막는다.
    implementation("org.springframework.data:spring-data-jdbc")

    compileOnly("org.projectlombok:lombok")
    annotationProcessor(springBootBom)
    annotationProcessor("org.projectlombok:lombok")

    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.assertj:assertj-core")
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

tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.add("-parameters")
}
