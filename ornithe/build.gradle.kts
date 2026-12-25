plugins {
    id("fabric-loom") version "1.18-SNAPSHOT"
    id("ploceus") version "1.18-SNAPSHOT"
}

val minecraftVersion = property("minecraft_version").toString()
val javaVersion = property("java_version").toString().toInt()
val oslVersion = property("osl_version").toString()
val hotwireVersion = rootDir.resolve("../gradle.properties").readLines()
    .first { it.startsWith("mod_version=") }.substringAfter("=")

version = "$hotwireVersion+mc$minecraftVersion.unofficial.${property("port_build")}"
base.archivesName = "hotwire"

repositories {
    mavenCentral()
}

// The files of fabric/ that reused.txt names, compiled as they are. One with a version of its own in here is left out.
val authorsFiles = file("../fabric/src/main/java/dev/moon/hotwire/fabric")
val reusedNames = file("reused.txt").readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
    .filter { !file("src/main/java/dev/moon/hotwire/fabric/$it.java").exists() }
val reusedSources = tasks.register<Sync>("reusedSources") {
    from(authorsFiles) {
        reusedNames.forEach { include("$it.java") }
        into("dev/moon/hotwire/fabric")
    }
    into(layout.buildDirectory.dir("reused"))
}

// The engine and the UI, compiled as they are against the 1.8.9 game's libraries.
sourceSets.main {
    java.srcDir("../common/src/main/java")
    java.srcDir(reusedSources)
}

val mixinCopy: SourceSet by sourceSets.creating {
    java.setSrcDirs(listOf("../common/src/mixinCopy/java"))
    resources.setSrcDirs(listOf("../common/src/mixinCopy/resources"))
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    mappings(ploceus.featherMappings(property("feather_build").toString()))
    modImplementation("net.fabricmc:fabric-loader:${property("loader_version")}")
    ploceus.dependOsl(oslVersion)

    compileOnly("org.jspecify:jspecify:1.0.0")
    compileOnly("com.google.errorprone:error_prone_annotations:2.50.0")

    // For the button on OneConfig's page, which is written in Kotlin. Whoever has OneConfig has this too.
    compileOnly("org.jetbrains.kotlin:kotlin-stdlib:2.2.21") { isTransitive = false }

    // The window library that OneClient's Pylon brings along; only FileDrops knows it, and only where it is there.
    compileOnly("org.lwjgl:lwjgl-sdl:3.4.1") { isTransitive = false }
    compileOnly("org.lwjgl:lwjgl:3.4.1") { isTransitive = false }

    // What Fabric Loader brings along; the copy of Mixin is built against its insides.
    for (part in listOf("net.fabricmc:sponge-mixin:0.17.5+mixin.0.8.7", "io.github.llamalad7:mixinextras-fabric:0.5.5",
            "org.ow2.asm:asm:9.10.1", "org.ow2.asm:asm-tree:9.10.1", "org.jspecify:jspecify:1.0.0")) {
        "mixinCopyCompileOnly"(part)
    }
}

java {
    sourceCompatibility = JavaVersion.toVersion(javaVersion)
    targetCompatibility = JavaVersion.toVersion(javaVersion)
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = javaVersion
    options.compilerArgs.addAll(listOf("-Xmaxerrs", "2000", "-Xlint:none"))
}

val mixinCopyJar = tasks.register<Jar>("mixinCopyJar") {
    from(mixinCopy.output)
    archiveFileName = "mixin-copy.jar"
    destinationDirectory = layout.buildDirectory.dir("mixinCopy")
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

tasks.processResources {
    from("../common/src/main/resources")
    from("../fabric/src/main/resources") { include("assets/**", "META-INF/services/**") }
    from(mixinCopyJar) { into("dev/moon/hotwire/mixin_copy") }

    val expanded = mapOf("version" to version.toString(), "minecraft" to minecraftVersion,
            "java" to javaVersion.toString(), "loader" to "0.19.5", "osl" to oslVersion)
    inputs.properties(expanded)
    filesMatching("fabric.mod.json") { expand(expanded) }
}

tasks.jar {
    from("../LICENSE.md")
    manifest {
        attributes(
            "Launcher-Agent-Class" to "dev.moon.hotwire.jvm.AgentMain",
            "Can-Redefine-Classes" to "true",
            "Can-Retransform-Classes" to "true",
        )
    }
}
