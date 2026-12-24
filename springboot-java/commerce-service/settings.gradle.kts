rootProject.name = "commerce-service"

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

include("application")
include("bootstrap:bootstrap-api")
include("adapter-in:adapter-in-web-api")
include("adapter-out:adapter-out-cache-caffeine")
include("adapter-out:adapter-out-jdbc")
include("adapter-out:adapter-out-msa-http")
include("adapter-out:adapter-out-notification-dummy")
include("support:support-logging")
