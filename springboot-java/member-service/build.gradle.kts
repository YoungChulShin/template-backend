import com.diffplug.gradle.spotless.SpotlessExtension

plugins {
    id("com.diffplug.spotless") version "8.12.0" apply false
}

subprojects {
    pluginManager.withPlugin("java") {
        pluginManager.apply("com.diffplug.spotless")

        extensions.configure<SpotlessExtension> {
            java {
                palantirJavaFormat()
            }
        }
    }
}
