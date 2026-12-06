rootProject.name = "commerce-service"

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

include("application")
include("bootstrap:bootstrap-api")
include("adapter-driven:adapter-driven-jpa")
