package com.example.url_checker

import android.app.Application

/** Created by Android before any screen or worker, so the container exists for all of them. */
class LinkGuardApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
