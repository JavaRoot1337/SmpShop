plugins {
    java
    id("com.gradleup.shadow") version "9.6.1"
}

group = "ru.javaroot.smpshop"
version = "2.0.2"

val targetJava = 21
val paperApiVersion = property("paperApiVersion").toString()
val modernPaperApiVersion = property("modernPaperApiVersion").toString()
val sqliteVersion = property("sqliteVersion").toString()
val hikariVersion = property("hikariVersion").toString()
val mysqlVersion = property("mysqlVersion").toString()
val gsonVersion = property("gsonVersion").toString()
val vaultApiVersion = property("vaultApiVersion").toString()
val playerPointsVersion = property("playerPointsVersion").toString()
val placeholderApiVersion = property("placeholderApiVersion").toString()
val junitVersion = property("junitVersion").toString()

val modernPaperApi = configurations.create("modernPaperApi") {
    extendsFrom(configurations.implementation.get())
}

val sqliteNativePlatforms = listOf(
    "Linux/x86_64",
    "Linux/aarch64",
    "Linux-Musl/x86_64",
    "Linux-Musl/aarch64",
    "Windows/x86_64",
    "Windows/aarch64",
    "Mac/x86_64",
    "Mac/aarch64"
)

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.extendedclip.com/content/repositories/placeholderapi/")
    maven("https://repo.rosewooddev.io/repository/public/")
    maven("https://jitpack.io")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperApiVersion")
    compileOnly("org.jetbrains:annotations:24.1.0")
    compileOnly("com.github.MilkBowl:VaultAPI:$vaultApiVersion") {
        isTransitive = false
    }
    compileOnly("org.black_ixx:playerpoints:$playerPointsVersion") {
        isTransitive = false
    }
    compileOnly("me.clip:placeholderapi:$placeholderApiVersion") {
        isTransitive = false
    }
    implementation("org.xerial:sqlite-jdbc:$sqliteVersion")
    implementation("com.zaxxer:HikariCP:$hikariVersion") {
        exclude(group = "org.slf4j")
    }
    implementation("com.mysql:mysql-connector-j:$mysqlVersion") {
        exclude(group = "com.google.protobuf")
    }
    implementation("com.google.code.gson:gson:$gsonVersion")

    modernPaperApi("io.papermc.paper:paper-api:$modernPaperApiVersion")
    modernPaperApi("org.jetbrains:annotations:24.1.0")
    modernPaperApi("com.github.MilkBowl:VaultAPI:$vaultApiVersion") {
        isTransitive = false
    }
    modernPaperApi("org.black_ixx:playerpoints:$playerPointsVersion") {
        isTransitive = false
    }
    modernPaperApi("me.clip:placeholderapi:$placeholderApiVersion") {
        isTransitive = false
    }

    testImplementation("org.junit.jupiter:junit-jupiter:$junitVersion")
    testImplementation("io.papermc.paper:paper-api:$paperApiVersion")
    testImplementation("com.github.MilkBowl:VaultAPI:$vaultApiVersion") {
        isTransitive = false
    }
    testImplementation("org.black_ixx:playerpoints:$playerPointsVersion") {
        isTransitive = false
    }
    testImplementation("me.clip:placeholderapi:$placeholderApiVersion") {
        isTransitive = false
    }
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(targetJava))
}

tasks {
    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(targetJava)
    }

    processResources {
        filteringCharset = "UTF-8"
        val props = mapOf("version" to project.version.toString())
        inputs.properties(props)
        filesMatching("paper-plugin.yml") {
            expand(props)
        }
    }

    test {
        useJUnitPlatform()
    }

    jar {
        enabled = false
        archiveBaseName.set("SmpShop")
    }

    register<JavaCompile>("compileModernJava") {
        description = "Compiles sources against Paper 26.x API."
        group = "verification"
        source(sourceSets.main.get().allJava)
        classpath = modernPaperApi
        destinationDirectory.set(layout.buildDirectory.dir("classes/java/modern"))
        javaCompiler.set(project.extensions.getByType(JavaToolchainService::class.java).compilerFor {
            languageVersion.set(JavaLanguageVersion.of(25))
        })
        options.encoding = "UTF-8"
        options.release.set(targetJava)
    }

    check {
        dependsOn("compileModernJava")
    }

    shadowJar {
        archiveBaseName.set("SmpShop")
        archiveClassifier.set("")
        duplicatesStrategy = DuplicatesStrategy.INCLUDE
        mergeServiceFiles()
        relocate("com.google.gson", "ru.javaroot.smpshop.libs.gson")
        relocate("com.zaxxer.hikari", "ru.javaroot.smpshop.libs.hikari")
        relocate("com.mysql", "ru.javaroot.smpshop.libs.mysql")
        eachFile {
            if (path.startsWith("org/sqlite/native/")
                && sqliteNativePlatforms.none { platform ->
                    path.startsWith("org/sqlite/native/$platform/")
                }
            ) {
                exclude()
            }
        }
    }

    build {
        dependsOn(shadowJar)
    }
}
