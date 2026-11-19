plugins {
    java
    id("io.github.rodm.teamcity-server") version "1.5.5"
}

repositories {
    mavenCentral()
    maven { url = uri("https://download.jetbrains.com/teamcity-repository") }
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

dependencies {
    agent(project(path = ":pre-checkout-unlocker-agent", configuration = "plugin"))
}

teamcity {
    version = project.property("teamcityVersion") as String
    server {
        descriptor {
            name = "pre-checkout-unlocker"
            displayName = "Pre-Checkout Unlocker"
            version = project.version.toString()
            vendorName = ""
            description = "Kills processes that lock files in the checkout directory on Windows agents before checkout, using the Sysinternals handle.exe tool."
            useSeparateClassloader = true
            allowRuntimeReload = true
            nodeResponsibilitiesAware = true
        }
    }
}
