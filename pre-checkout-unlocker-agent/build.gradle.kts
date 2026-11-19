plugins {
    java
    id("io.github.rodm.teamcity-agent") version "1.5.5"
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
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

configurations.matching { it.name.startsWith("test") }.configureEach {
    exclude(group = "org.jetbrains.teamcity", module = "tests-support")
}

teamcity {
    version = project.property("teamcityVersion") as String
    agent {
        descriptor {
            pluginDeployment {
                useSeparateClassloader = true
            }
        }
    }
}

tasks.test { useJUnitPlatform() }

// Agents unpack each agent zip into a directory named after the file. A stable name makes
// an update replace the previous version instead of loading next to it.
tasks.named<Zip>("agentPlugin") {
    archiveFileName.set("pre-checkout-unlocker.zip")
}
