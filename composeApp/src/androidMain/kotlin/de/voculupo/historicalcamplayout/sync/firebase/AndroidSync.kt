package de.voculupo.historicalcamplayout.sync.firebase

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.sync.SyncViewModel
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.FirebaseOptions
import dev.gitlive.firebase.initialize
import java.lang.ref.WeakReference

/** [register] in onCreate (again after every rotation): signing in needs the activity of the moment. */
object AndroidSync {
    private var activity = WeakReference<Activity>(null)

    /** Firebase can be set up only once per process, which may outlive the activity and its view models. */
    private var cloud: FirebaseCloud? = null

    fun register(activity: Activity) {
        this.activity = WeakReference(activity)
    }

    /** Null while syncing isn't offered. */
    @Composable
    fun viewModel(planner: PlannerViewModel): SyncViewModel? {
        val isDebug = LocalContext.current.packageName.endsWith(".test")
        val project = (if (isDebug) TEST_PROJECT else RELEASED_PROJECT) ?: return null
        return viewModel { planner.syncWith(cloud ?: newCloud(project, isDebug).also { cloud = it }) }
    }

    private fun newCloud(
        project: FirebaseProject,
        isTest: Boolean,
    ): FirebaseCloud {
        val context = activity.get()?.applicationContext
        val options = FirebaseOptions(project.androidAppId, project.apiKey, projectId = project.projectId)
        val login = AndroidGoogleLogin(project.webClientId) { activity.get() }
        return FirebaseCloud(Firebase.initialize(context, options, "sync"), login, isTest = isTest)
    }
}
