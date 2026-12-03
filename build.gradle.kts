// The library build. The contract and status model are plain Java, so the JVM
// tests need no Android runtime; AGP still produces the AAR and the Maven
// Central publication because that is what the apps consume.
plugins {
    alias(libs.plugins.android.library)
    `maven-publish`
    `signing`
    // Maven Central accepts uploads through the Central Portal API only (the
    // legacy OSSRH deploy protocol was retired in 2025). Nmcp stages the
    // publications, signs nothing itself, and uploads one bundle.
    alias(libs.plugins.nmcp)
    alias(libs.plugins.nmcp.aggregation)
}

group = "io.github.mbanucu"
// Central refuses to overwrite a version, so releases pass their version in:
//   ./gradlew publishAggregationToCentralPortal -PVERSION_NAME=0.1.0
// -Pversion works too, the conventional Gradle spelling used for smoke builds.
// The resolved value is used both for the AAR and for the setup_framework_version
// resource, so About and the menu always show the published version.
val frameworkVersion = providers.gradleProperty("VERSION_NAME")
    .orElse(providers.gradleProperty("version"))
    .getOrElse(libs.versions.projectVersion.get())
version = frameworkVersion

android {
    namespace = "io.github.mbanucu"
    compileSdk = libs.versions.compileSdk.get().toInt()
    buildToolsVersion = libs.versions.buildTools.get()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        testApplicationId = "io.github.mbanucu.termux.setup.test"

        // The generated resource is the runtime source of truth. BuildConfig is
        // not enabled: the version is UI data, not a Java constant.
        resValue("string", "setup_framework_version", frameworkVersion)
    }

    // AGP 9 keeps generated resource values behind an explicit feature flag.
    // resValue below needs it; BuildConfig stays off.
    buildFeatures {
        resValues = true
    }

    // AGP 9 removed targetSdk from the library DSL: a library does not declare
    // an install target, and the consuming app owns that. 35 stays the version
    // the framework is linted and tested against.
    testOptions {
        targetSdk = libs.versions.targetSdk.get().toInt()
    }

    compileOptions {
        sourceCompatibility = JavaVersion.toVersion(libs.versions.java.get())
        targetCompatibility = JavaVersion.toVersion(libs.versions.java.get())
    }

    publishing {
        singleVariant("release") {
            // Both are Maven Central requirements: a sources jar and a javadoc
            // jar next to every artifact.
            withSourcesJar()
            withJavadocJar()
        }
    }

    lint {
        targetSdk = libs.versions.targetSdk.get().toInt()
        abortOnError = true
        warningsAsErrors = false
    }
}

dependencies {
    // Pinned so both consuming apps resolve the same low-level Termux pieces.
    implementation(libs.android.accessible.terminal)
    implementation(libs.termux.run.command)
    implementation(libs.termux.result)

    testImplementation(libs.junit)

    // The screen layer is exercised on a hosted emulator; these are test-only
    // and never reach the AAR.
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.espresso.intents)
    // UiDevice.takeScreenshot writes the real screen bitmap for docs/ui.md.
    androidTestImplementation(libs.androidx.test.uiautomator)
}

// Maven Central requires a PGP signature on every file. The keys stay out of the
// repository: CI supplies them as secrets and a local release can export them
// into the environment. Without a key the build still works, which is what
// `assembleRelease` and `publishToMavenLocal` rely on.
val signingKey = providers.environmentVariable("SIGNING_KEY")
val signingPassword = providers.environmentVariable("SIGNING_PASSWORD").getOrElse("")

signing {
    if (signingKey.isPresent) {
        useInMemoryPgpKeys(signingKey.get(), signingPassword)
    }
}

nmcpAggregation {
    centralPortal {
        username.set(providers.environmentVariable("MAVEN_CENTRAL_USERNAME"))
        password.set(providers.environmentVariable("MAVEN_CENTRAL_PASSWORD"))
        // AUTOMATIC publishes as soon as the portal has validated the bundle.
        // Set USER_MANAGED if a human should press Publish on each release.
        publishingType.set("AUTOMATIC")
    }
}

dependencies {
    // The single-project form of the aggregation: the upload task otherwise
    // collects the subprojects' publications, and there are none here.
    add("nmcpAggregation", project(":"))
}

afterEvaluate {
    publishing {
        publications {
            create<MavenPublication>("release") {
                from(components["release"])
                artifactId = "termux-setup-framework"
                pom {
                    name.set("termux-setup-framework")
                    description.set(
                        "Agent-agnostic Android setup contract for Termux-based " +
                            "agent installers: consent, commands, capabilities and status."
                    )
                    url.set("https://github.com/MBanucu/termux-setup-framework")
                    licenses {
                        license {
                            name.set("GNU General Public License v3.0 or later")
                            url.set("https://www.gnu.org/licenses/gpl-3.0-standalone.html")
                        }
                    }
                    developers {
                        developer {
                            id.set("MBanucu")
                            name.set("MBanucu")
                            url.set("https://github.com/MBanucu")
                        }
                    }
                    scm {
                        connection.set(
                            "scm:git:https://github.com/MBanucu/termux-setup-framework.git"
                        )
                        developerConnection.set(
                            "scm:git:ssh://git@github.com/MBanucu/termux-setup-framework.git"
                        )
                        url.set("https://github.com/MBanucu/termux-setup-framework")
                    }
                }
            }
        }
    }

    // The publication is created above and does not exist while the build script
    // is evaluated, so signing is wired here rather than in the `signing` block.
    signing {
        if (signingKey.isPresent) sign(publishing.publications)
    }
}
