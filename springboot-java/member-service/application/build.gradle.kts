plugins {
    java
    `java-test-fixtures`
}

repositories {
    mavenCentral()
}

dependencies {
    val springBootBom = platform("org.springframework.boot:spring-boot-dependencies:4.2.0")
    implementation(springBootBom)
    implementation("org.springframework:spring-core")
    implementation("org.springframework:spring-context")
    implementation("org.springframework:spring-tx")
    implementation("org.springframework.data:spring-data-relational")

    compileOnly("org.projectlombok:lombok")
    annotationProcessor(springBootBom)
    annotationProcessor("org.projectlombok:lombok")

    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.assertj:assertj-core")
    testFixturesImplementation("org.instancio:instancio-core:6.1.0")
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
