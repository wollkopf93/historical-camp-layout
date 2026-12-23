package de.voculupo.historicalcamplayout

import android.app.Application
import de.voculupo.historicalcamplayout.di.startAppKoin

class LagerplanerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startAppKoin(this)
    }
}
