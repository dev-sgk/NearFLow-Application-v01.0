package com.nascraft.neerflow

import android.app.Application
import com.nascraft.neerflow.data.model.AppLanguage
import com.nascraft.neerflow.di.AppContainer
import java.util.Locale

class NeerFlowApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        val initialLang = AppLanguage.fromTag(Locale.getDefault().language)
        container = AppContainer(this, initialLang)
    }
}
