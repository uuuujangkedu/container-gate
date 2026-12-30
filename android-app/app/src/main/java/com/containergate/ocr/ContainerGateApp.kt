package com.containergate.ocr

import android.app.Application
import com.containergate.ocr.di.AppContainer

class ContainerGateApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Ensure private gate_photos directory and .nomedia exist immediately on app startup
        container.photoStorage.getPhotoDir()
    }
}
