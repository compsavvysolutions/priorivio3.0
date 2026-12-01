package com.compsavvy.priorivio

import android.app.Application
import com.compsavvy.priorivio.data.AppContainer
import com.compsavvy.priorivio.notify.createChannels

class PriorivioApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        createChannels(this)
    }
}
