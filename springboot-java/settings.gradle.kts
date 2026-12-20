rootProject.name = "springboot-java"

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

include(
    "member-service:application",
    "member-service:bootstrap:bootstrap-api",
    "member-service:adapter-in:adapter-in-web-api",
    "member-service:adapter-out:adapter-out-jdbc",
    "commerce-service:application",
    "commerce-service:bootstrap:bootstrap-api",
    "commerce-service:adapter-in:adapter-in-web-api",
    "commerce-service:adapter-out:adapter-out-jdbc",
    "commerce-service:adapter-out:adapter-out-msa-http",
    "commerce-service:adapter-out:adapter-out-notification-dummy",
)
