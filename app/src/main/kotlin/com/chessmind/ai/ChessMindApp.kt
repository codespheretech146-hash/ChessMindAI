package com.chessmind.ai

import android.app.Application
import com.chessmind.ai.di.AppContainer

class ChessMindApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.initializeRuntime()
    }
}
