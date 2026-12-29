plugins {
    kotlin("jvm")
    application
}

group = "com.sal7one"
version = "6.0"

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":protocol"))
    implementation("org.bouncycastle:bcpkix-jdk18on:1.87")
    testImplementation(kotlin("test-junit"))
}

application {
    mainClass.set("com.sal7one.socketserver.MainKt")
    applicationName = "sensor-socket"
}
