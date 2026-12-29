package com.nascraft.nerzo

import android.app.Application
import com.nascraft.nerzo.data.model.AppLanguage
import com.nascraft.nerzo.di.AppContainer
import java.util.Locale

class NerzoApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        val initialLang = AppLanguage.fromTag(Locale.getDefault().language)
        container = AppContainer(this, initialLang)
    }
}
