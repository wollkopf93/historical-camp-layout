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

internal val RELEASED_PROJECT: FirebaseProject =
    FirebaseProject(
        projectId = "lagerplaner-ece98",
        apiKey = "AIzaSyDl6Dl-kHKDM_O0-cvKgIcBILCFWfSG1CU",
        androidAppId = "1:576801294848:android:afa780938e431b64e426e5",
        desktopAppId = "1:576801294848:web:4ee3c080c153e0b7e426e5",
        webClientId = "576801294848-ghh3bq2m97q91q5ecjagegvub0mnhqi4.apps.googleusercontent.com",
        desktopClientId = "576801294848-g883bha1idgkkaren1g40hhphktu6o15.apps.googleusercontent.com",
    )

/** For debug builds only, see firebase/README.md. */
internal val TEST_PROJECT: FirebaseProject =
    FirebaseProject(
        projectId = "lagerplaner-test",
        apiKey = "AIzaSyBk9OblXDrldQ9Q7eoMzMoNkCQgO0r2xlI",
        androidAppId = "1:370493148153:android:2fd4a23c9ef8863f384b28",
        desktopAppId = "1:370493148153:web:b3afa7086606e080384b28",
        webClientId = "370493148153-u4vvjahnshrh92kfmq315okbi72hve5o.apps.googleusercontent.com",
        desktopClientId = "370493148153-nht0k8i7kupv8so63qg92k9ob36vbsfh.apps.googleusercontent.com",
    )
