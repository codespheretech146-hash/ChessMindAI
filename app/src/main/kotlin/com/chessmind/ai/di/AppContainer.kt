package com.chessmind.ai.di

import android.content.Context
import com.chessmind.ai.MainActivity
import com.chessmind.ai.core.ai.AiExplanationClient
import com.chessmind.ai.core.data.db.ChessMindDatabase
import com.chessmind.ai.core.data.repository.AnalysisHistoryRepository
import com.chessmind.ai.core.data.settings.SettingsRepository
import com.chessmind.ai.core.engine.uci.StockfishEngine
import com.chessmind.ai.core.ui.board.PieceDrawables
import com.chessmind.ai.core.vision.BoardRecognitionPipeline
import com.chessmind.ai.core.vision.OpenCvInitializer
import com.chessmind.ai.core.vision.classify.TemplateLibrary
import com.chessmind.ai.feature.overlay.OverlayBridge

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: ChessMindDatabase by lazy {
        ChessMindDatabase.getInstance(appContext)
    }

    val historyRepository: AnalysisHistoryRepository by lazy {
        AnalysisHistoryRepository(database.analysisDao())
    }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(appContext)
    }

    val stockfishEngine: StockfishEngine by lazy {
        StockfishEngine(appContext)
    }

    val templateLibrary: TemplateLibrary by lazy {
        TemplateLibrary(
            context = appContext,
            defaultProvider = { PieceDrawables.rasterizeDefaultTemplates(appContext, sizePx = 64) },
        )
    }

    val recognitionPipeline: BoardRecognitionPipeline by lazy {
        BoardRecognitionPipeline(templateLibrary = templateLibrary)
    }

    val aiClient: AiExplanationClient by lazy {
        AiExplanationClient()
    }

    fun initializeRuntime() {
        OpenCvInitializer.ensureInitialized()
        OverlayBridge.settingsRepository = settingsRepository
        OverlayBridge.stockfishEngine = stockfishEngine
        OverlayBridge.recognitionPipeline = recognitionPipeline
        OverlayBridge.aiClient = aiClient
        OverlayBridge.launchMainActivityClass = MainActivity::class.java
    }
}
