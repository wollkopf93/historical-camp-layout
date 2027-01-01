package de.voculupo.historicalcamplayout.sync.firebase

/** How the app finds its Firebase project. None of it is secret: what somebody may do there is up to the access rules. */
internal data class FirebaseProject(
    val projectId: String,
    val apiKey: String,
    val androidAppId: String,
    val desktopAppId: String,
    val webClientId: String,
    val desktopClientId: String,
)

/**
 * Null until syncing is released. The app then offers no sync and never connects to Firebase, and the Android release
 * has no internet permission: delete androidApp/src/release/AndroidManifest.xml together with this null.
 */
internal val RELEASED_PROJECT: FirebaseProject? = null

/** For debug builds only, see firebase/README.md. */
internal val TEST_PROJECT: FirebaseProject? =
    FirebaseProject(
        projectId = "lagerplaner-test",
        apiKey = "AIzaSyBk9OblXDrldQ9Q7eoMzMoNkCQgO0r2xlI",
        androidAppId = "1:370493148153:android:2fd4a23c9ef8863f384b28",
        desktopAppId = "1:370493148153:web:b3afa7086606e080384b28",
        webClientId = "370493148153-u4vvjahnshrh92kfmq315okbi72hve5o.apps.googleusercontent.com",
        desktopClientId = "370493148153-nht0k8i7kupv8so63qg92k9ob36vbsfh.apps.googleusercontent.com",
    )
