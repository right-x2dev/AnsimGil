package com.idmlab.ansimgil.app

import android.app.Application

class AnsimGilApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
