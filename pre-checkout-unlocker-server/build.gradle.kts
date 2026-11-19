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
    implementation(project(":pre-checkout-unlocker-common"))
    agent(project(path = ":pre-checkout-unlocker-agent", configuration = "plugin"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

teamcity {
    version = project.property("teamcityVersion") as String
    server {
        descriptor {
            name = "pre-checkout-unlocker"
            displayName = "Pre-Checkout Unlocker"
            version = project.version.toString()
            vendorName = ""
            description = "Kills processes that lock files in the checkout directory on Windows agents before checkout, using the Sysinternals handle.exe tool, and delivers that tool to Windows agents."
            useSeparateClassloader = true
            allowRuntimeReload = true
            nodeResponsibilitiesAware = true
        }
    }
}

configurations.matching { it.name.startsWith("test") }.configureEach {
    exclude(group = "org.jetbrains.teamcity", module = "tests-support")
}

tasks.test { useJUnitPlatform() }

// A stable file name makes each upload replace the previous version on the server.
tasks.named<Zip>("serverPlugin") {
    archiveFileName.set("pre-checkout-unlocker.zip")
}
