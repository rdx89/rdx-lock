import java.net.URI

plugins {
    id("com.android.application") version "8.13.2" apply false
    id("com.android.library") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.3.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.0" apply false
}

subprojects {
    plugins.withId("com.android.application") {
        val verifyReleaseConfiguration by tasks.registering {
            doLast {
                val configuration = System.getenv()
                val names = listOf(
                    "RDX_FIREBASE_API_KEY", "RDX_ENDPOINT", "RDX_SIGNING_FILE",
                    "RDX_STORE_PASSWORD", "RDX_KEY_ALIAS", "RDX_KEY_PASSWORD"
                )
                val missing = names.filter { configuration[it].isNullOrBlank() }
                check(missing.isEmpty()) { "Release configuration missing: ${missing.joinToString()}" }
                val endpoint = URI(configuration.getValue("RDX_ENDPOINT"))
                check(endpoint.scheme == "https" && endpoint.host != null && endpoint.userInfo == null) {
                    "RDX_ENDPOINT must be an HTTPS URL"
                }
                check(rootProject.file(configuration.getValue("RDX_SIGNING_FILE")).isFile) {
                    "Release keystore file could not be found"
                }
            }
        }
        tasks.matching { it.name == "preReleaseBuild" }.configureEach {
            dependsOn(verifyReleaseConfiguration)
        }
    }
}
