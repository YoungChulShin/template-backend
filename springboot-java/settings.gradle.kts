rootProject.name = "springboot-java"

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

include(
    "member-service:application",
    "member-service:bootstrap:bootstrap-api",
    "member-service:adapter-driving:adapter-driving-web-api",
    "member-service:adapter-driven:adapter-driven-jpa",
    "commerce-service:application",
    "commerce-service:bootstrap:bootstrap-api",
    "commerce-service:adapter-driving:adapter-driving-web-api",
    "commerce-service:adapter-driven:adapter-driven-jpa",
    "commerce-service:adapter-driven:adapter-driven-redis",
)
