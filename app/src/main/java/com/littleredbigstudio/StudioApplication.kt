package com.littleredbigstudio

import android.app.Application
import com.littleredbigstudio.brain.HealthStatus
import com.littleredbigstudio.brain.RedThinkingEngine
import com.littleredbigstudio.brain.SelfHealingCoordinator
import com.littleredbigstudio.brain.SystemHealthMonitor
import com.littleredbigstudio.data.BuddyAiRepository
import com.littleredbigstudio.data.FirestoreRepository
import com.littleredbigstudio.data.RvcWorkerClient
import com.littleredbigstudio.data.StudioRepository
import com.littleredbigstudio.data.SupabaseRepository
import com.littleredbigstudio.data.WebResearchRepository

class StudioApplication : Application() {
    lateinit var studioRepository: StudioRepository
        private set

    lateinit var supabaseRepository: SupabaseRepository
        private set

    lateinit var healthMonitor: SystemHealthMonitor
        private set

    lateinit var selfHealingCoordinator: SelfHealingCoordinator
        private set

    lateinit var redThinkingEngine: RedThinkingEngine
        private set

    lateinit var webResearchRepository: WebResearchRepository
        private set

    lateinit var buddyAiRepository: BuddyAiRepository
        private set

    lateinit var rvcWorkerClient: RvcWorkerClient
        private set

    val firestoreRepository: FirestoreRepository by lazy {
        FirestoreRepository(applicationContext)
    }

    override fun onCreate() {
        super.onCreate()
        // Note: Firebase App Check is intentionally initialized in MainActivity.onCreate(intent)
        studioRepository = StudioRepository(applicationContext)
        supabaseRepository = SupabaseRepository()
        healthMonitor = SystemHealthMonitor()
        selfHealingCoordinator = SelfHealingCoordinator(healthMonitor)
        redThinkingEngine = RedThinkingEngine.fromAssets(applicationContext)
        webResearchRepository = WebResearchRepository(healthMonitor, selfHealingCoordinator)
        buddyAiRepository = BuddyAiRepository(healthMonitor, selfHealingCoordinator)
        rvcWorkerClient = RvcWorkerClient(healthMonitor, selfHealingCoordinator)

        val integrity = redThinkingEngine.integrityReport()
        healthMonitor.report(
            id = "thinking_layer",
            status = if (integrity.verifiedIntact) HealthStatus.HEALTHY else HealthStatus.DEGRADED,
            detail = if (integrity.verifiedIntact) {
                "Verified ${integrity.loadedCount}/${integrity.expectedCount} private entries intact"
            } else {
                "Loaded ${integrity.loadedCount}/${integrity.expectedCount} entries"
            },
        )
    }
}
