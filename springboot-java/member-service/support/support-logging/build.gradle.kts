plugins {
    java
}

repositories {
    mavenCentral()
}

dependencies {
    // logback-spring.xml에서만 사용한다. Java 코드는 SLF4J로 로그를 남긴다.
    runtimeOnly("net.logstash.logback:logstash-logback-encoder:9.0")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}
