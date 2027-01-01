package de.voculupo.historicalcamplayout.sync.firebase

/** How the app finds its Firebase project. None of it is secret: what somebody may do there is up to the access rules. */
internal data class FirebaseProject(
    val projectId: String,
    val apiKey: String,
    val androidAppId: String,
    val desktopAppId: String,
    val webClientId: String,
    val desktopClientId: String,
    /** Null in the test version, which asks for it. */
    val desktopClientSecret: String?,
)

/** Null until syncing is released. The app then offers no sync and never connects to Firebase. */
internal val RELEASED_PROJECT: FirebaseProject? = null

/** For the test version only, see firebase/README.md. */
internal val TEST_PROJECT =
    FirebaseProject(
        projectId = "lagerplaner-ece98",
        apiKey = "AIzaSyDl6Dl-kHKDM_O0-cvKgIcBILCFWfSG1CU",
        androidAppId = "1:576801294848:android:afa780938e431b64e426e5",
        desktopAppId = "1:576801294848:web:4ee3c080c153e0b7e426e5",
        webClientId = "576801294848-ghh3bq2m97q91q5ecjagegvub0mnhqi4.apps.googleusercontent.com",
        desktopClientId = "576801294848-g883bha1idgkkaren1g40hhphktu6o15.apps.googleusercontent.com",
        desktopClientSecret = null,
    )
