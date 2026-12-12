package com.example

import android.content.Context
import com.example.core.DocumentExportEngine
import com.example.core.EncryptedBackupManager
import com.example.core.FirebaseAiLogicClient
import com.example.core.HybridAiEngine
import com.example.core.LocalLlmRunner
import com.example.core.LocalModelManager
import com.example.core.MamoGatewayClient
import com.example.core.MoallemVoiceController
import com.example.data.AdminConfigAndEntitlementRepository
import com.example.data.MoallemRepository
import com.example.data.PreferencesRepository
import com.example.database.MoallemDatabase

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val database: MoallemDatabase = MoallemDatabase.getInstance(appContext)
    val repository: MoallemRepository = MoallemRepository(database.moallemDao())
    val preferences: PreferencesRepository = PreferencesRepository(appContext)
    val localLlmRunner: LocalLlmRunner = LocalLlmRunner(appContext)
    val localModelManager: LocalModelManager = LocalModelManager(appContext, database.moallemDao())
    val mamoGateway: MamoGatewayClient = MamoGatewayClient(appContext)
    val firebaseAi: FirebaseAiLogicClient = FirebaseAiLogicClient()
    val adminEntitlementRepo: AdminConfigAndEntitlementRepository = AdminConfigAndEntitlementRepository(appContext)
    val aiEngine: HybridAiEngine = HybridAiEngine(
        context = appContext,
        dao = database.moallemDao(),
        localLlmRunner = localLlmRunner,
        gatewayClient = mamoGateway,
        firebaseAiClient = firebaseAi,
    )
    val exporter: DocumentExportEngine = DocumentExportEngine(appContext)
    val exportEngine: DocumentExportEngine get() = exporter
    val backupManager: EncryptedBackupManager = EncryptedBackupManager(appContext, database.moallemDao())
    val voiceController: MoallemVoiceController = MoallemVoiceController(appContext)
}
