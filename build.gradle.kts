plugins {
    id("net.fabricmc.fabric-loom") version "1.14-SNAPSHOT"
    `maven-publish`
}

group = "dev.lumenmc"
version = "${property("mod.version")}+${property("deps.minecraft")}"
base.archivesName = "lumenwaypoints"

repositories {
    mavenCentral()
    maven("https://maven.terraformersmc.com/releases/") {
        content { includeGroupAndSubgroups("com.terraformersmc") }
    }
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    minecraft("com.mojang:minecraft:${property("deps.minecraft")}")
    implementation("net.fabricmc:fabric-loader:${property("deps.fabric_loader")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${property("deps.fabric_api")}")
    compileOnly("com.terraformersmc:modmenu:${property("deps.modmenu")}")
    runtimeOnly("com.terraformersmc:modmenu:${property("deps.modmenu")}")
    // LumenUI: shared GUI library. Release jar in libs/, not committed; see README.
    compileOnly(files("libs/lumenui-${property("deps.lumenui")}+${property("deps.minecraft")}.jar"))
    runtimeOnly(files("libs/lumenui-${property("deps.lumenui")}+${property("deps.minecraft")}.jar"))
}

java {
    withSourcesJar()
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

tasks.processResources {
    inputs.property("version", project.version)
    filesMatching("fabric.mod.json") { expand("version" to project.version) }
}

tasks.test {
    useJUnitPlatform()
}

fabricApi {
    configureTests {
        createSourceSet = true
        modId = "lumenwaypoints-gametest"
        enableClientGameTests = true
        eula = true
        clearRunDirectory = true
    }
}

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            artifactId = "lumenwaypoints"
            from(components["java"])
        }
    }
}
