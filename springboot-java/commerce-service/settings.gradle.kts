rootProject.name = "commerce-service"

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

include("application")
include("bootstrap:bootstrap-api")
include("adapter-driving:adapter-driving-web-api")
include("adapter-driven:adapter-driven-jpa")
include("adapter-driven:adapter-driven-redis")
