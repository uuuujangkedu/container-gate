package com.containergate.ocr.di

import android.content.Context
import com.containergate.ocr.data.local.GateDao
import com.containergate.ocr.data.local.GateDatabase
import com.containergate.ocr.data.local.SessionPreferences
import com.containergate.ocr.data.remote.SyncApiService
import com.containergate.ocr.data.repository.GateRepository
import com.containergate.ocr.export.ShiftExportManager
import com.containergate.ocr.media.PrivatePhotoStorage
import com.containergate.ocr.media.WhatsAppShareHelper
import com.containergate.ocr.ocr.OcrProcessor
import com.containergate.ocr.update.AppUpdateManager

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: GateDatabase = GateDatabase.getInstance(appContext)
    val gateDao: GateDao = database.gateDao()
    val sessionPreferences: SessionPreferences = SessionPreferences(appContext)
    val syncApiService: SyncApiService = SyncApiService()
    val photoStorage: PrivatePhotoStorage = PrivatePhotoStorage(appContext)
    val ocrProcessor: OcrProcessor = OcrProcessor(appContext)
    val whatsAppShareHelper: WhatsAppShareHelper = WhatsAppShareHelper(appContext, photoStorage)
    val shiftExportManager: ShiftExportManager = ShiftExportManager(appContext)
    val appUpdateManager: AppUpdateManager = AppUpdateManager(appContext)

    val repository: GateRepository = GateRepository(
        context = appContext,
        dao = gateDao,
        sessionPreferences = sessionPreferences,
        syncApiService = syncApiService,
        photoStorage = photoStorage
    )
}
