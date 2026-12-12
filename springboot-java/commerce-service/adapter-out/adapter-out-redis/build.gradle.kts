plugins {
    java
}

val servicePath = requireNotNull(parent?.parent).path.removeSuffix(":")

dependencies {
    implementation(project("${servicePath}:application"))
    implementation(platform("org.springframework.boot:spring-boot-dependencies:4.2.0"))
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation("org.springframework.boot:spring-boot-starter-json")
    implementation("org.springframework:spring-tx")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}
