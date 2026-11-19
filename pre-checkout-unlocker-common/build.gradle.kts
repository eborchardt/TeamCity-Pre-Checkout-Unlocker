plugins {
    java
    id("io.github.rodm.teamcity-common") version "1.5.5"
}

repositories {
    mavenCentral()
    maven { url = uri("https://download.jetbrains.com/teamcity-repository") }
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

teamcity {
    version = project.property("teamcityVersion") as String
}
