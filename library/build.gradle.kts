val versionName = "1.2.1"

val jdkVersion = 21
val flavors = listOf("x5", "native", "normal")

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.maven.publish)
}

kotlin {
    jvmToolchain(jdkVersion)
}

android {
    namespace = "com.github.caijunlin.prism"
    version = versionName
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt())
    }

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }

    flavorDimensions += "prism"
    productFlavors {
        create("x5") { dimension = "prism" }
        create("native") { dimension = "prism" }
        create("normal") {
            isDefault = true
            dimension = "prism"
        }
    }
    sourceSets {
        val eglKotlinPath = "src/core/egl/kotlin"
        getByName("x5") {
            assets.srcDir("src/facets/x5/assets")
            jniLibs.srcDir("src/facets/x5/jniLibs")
            kotlin.srcDirs("src/facets/x5/kotlin", eglKotlinPath)
        }
        getByName("native") {
            res.srcDir("src/facets/native/res")
            kotlin.srcDirs("src/facets/native/kotlin", eglKotlinPath)
        }
        getByName("normal") {
            kotlin.srcDir("src/facets/normal/kotlin")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    publishing {
        for (flavorName in flavors) {
            singleVariant("${flavorName}Release") {
                withSourcesJar()
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.toVersion(jdkVersion)
        targetCompatibility = JavaVersion.toVersion(jdkVersion)
    }

    buildFeatures {
        buildConfig = true
    }

    libraryVariants.all {
        val variantName = this.name
        outputs.all {
            val output = this as? com.android.build.gradle.internal.api.BaseVariantOutputImpl
            if (output != null) {
                output.outputFileName = "${android.namespace}-${variantName}-${versionName}.aar"
            }
        }
    }

}

dependencies {
    "x5Implementation"(fileTree(mapOf("dir" to "libs", "include" to listOf("*.jar"))))
    listOf("x5Implementation", "nativeImplementation").forEach { add(it, libs.libvlc) }
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}

// 配置 Maven 发布
publishing {
    publications {
        flavors.forEach { flavorName ->
            create<MavenPublication>("${flavorName}Release") {
                groupId = "com.github.caijunlin"
                artifactId = flavorName
                version = versionName
                afterEvaluate {
                    from(components["${flavorName}Release"])
                }
            }
        }
    }
}

tasks.register("createRelease") {
    description = "Create a GitHub release for the current version"
    group = "publishing"

    // 配置阶段提前提取到局部变量，避免 doLast 捕获脚本对象导致配置缓存序列化失败
    val tag = versionName
    val repoDir = rootProject.projectDir

    doLast {
        val checkProcess = ProcessBuilder("gh", "release", "view", tag)
            .directory(repoDir)
            .redirectErrorStream(true)
            .start()
        checkProcess.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        if (checkProcess.waitFor() == 0) {
            println("Release [$tag] already exists.")
            return@doLast
        }

        println("Release: $tag ...")
        val createProcess = ProcessBuilder(
            "gh",
            "release",
            "create",
            tag,
            "--title",
            tag,
            "--generate-notes"
        )
            .directory(repoDir)
            .redirectErrorStream(true)
            .start()
        val output =
            createProcess.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().trim() }
        val exitCode = createProcess.waitFor()
        if (output.isNotEmpty()) {
            println(output)
        }
        if (exitCode != 0) {
            throw GradleException("gh release create failed (exitCode=$exitCode)")
        }
        println("Success!")
    }
}
