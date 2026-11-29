plugins {
    java
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(project(":application"))
    implementation(platform("org.springframework.boot:spring-boot-dependencies:4.2.0"))
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}
