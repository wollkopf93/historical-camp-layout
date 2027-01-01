package de.voculupo.historicalcamplayout.sync.firebase

/** How the app finds its Firebase project. None of it is secret: what somebody may do there is up to the access rules. */
internal data class FirebaseProject(
    val projectId: String,
    val apiKey: String,
    val androidAppId: String,
    val desktopAppId: String,
    val webClientId: String,
    val desktopClientId: String,
    /** Null in debug builds, which ask for it. */
    val desktopClientSecret: String?,
)

/** Null until syncing is released. The app then offers no sync and never connects to Firebase. */
internal val RELEASED_PROJECT: FirebaseProject? = null

/** For debug builds only, see firebase/README.md. */
internal val TEST_PROJECT: FirebaseProject? = null
