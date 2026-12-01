package com.mindgrid.app

import android.app.Application

class MindGridApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.sound.load()
    }
}
