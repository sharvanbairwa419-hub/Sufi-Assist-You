package com.example

import android.app.Application
import com.example.data.SufiRepository

class SufiAssistApp : Application() {

    val repository: SufiRepository by lazy {
        SufiRepository.getInstance(this)
    }

    override fun onCreate() {
        super.onCreate()
        // Trigger repository warm-up for O(1) Payment Guard package cache
        repository.fastProtectedPackagesCache.value
    }
}
