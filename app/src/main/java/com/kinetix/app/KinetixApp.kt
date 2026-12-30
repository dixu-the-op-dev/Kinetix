package com.kinetix.app

import android.app.Application
import android.content.Intent
import com.kinetix.app.agent.AgentOrchestrator
import com.kinetix.app.agent.AgentRuntimeState
import com.kinetix.app.data.db.KinetixDatabase
import com.kinetix.app.data.prefs.KinetixPreferences
import com.kinetix.app.data.security.ApiKeyStore
import com.kinetix.app.service.WakeWordService
import com.kinetix.app.ui.components.JarvisState
import com.kinetix.app.util.PermissionHelper

class KinetixApp : Application() {

    lateinit var preferences: KinetixPreferences
        private set
    lateinit var apiKeyStore: ApiKeyStore
        private set
    lateinit var database: KinetixDatabase
        private set
    lateinit var orchestrator: AgentOrchestrator
        private set

    override fun onCreate() {
        super.onCreate()
        preferences = KinetixPreferences(this)
        apiKeyStore = ApiKeyStore(this)
        database = KinetixDatabase.getInstance(this)
        orchestrator = AgentOrchestrator(
            context = this,
            prefs = preferences,
            keyStore = apiKeyStore,
            historyDao = database.historyDao()
        )
    }

    fun startOneShotVoiceListen() {
        if (!PermissionHelper.hasMicrophone(this)) {
            AgentRuntimeState.setJarvisState(JarvisState.ERROR, "Microphone permission required")
            return
        }
        val intent = Intent(this, WakeWordService::class.java).apply {
            action = WakeWordService.ACTION_SUMMON_COMMAND
        }
        startForegroundService(intent)
    }
}
