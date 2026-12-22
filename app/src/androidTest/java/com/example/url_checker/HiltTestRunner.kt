package com.example.url_checker

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner
import dagger.hilt.android.testing.HiltTestApplication

/**
 * Runs the instrumented tests in HiltTestApplication instead of LinkGuardApp, so a @HiltAndroidTest can
 * swap modules for fakes. Tests without Hilt are not affected, they build what they need themselves.
 */
class HiltTestRunner : AndroidJUnitRunner() {
    override fun newApplication(cl: ClassLoader?, className: String?, context: Context?): Application =
        super.newApplication(cl, HiltTestApplication::class.java.name, context)
}
