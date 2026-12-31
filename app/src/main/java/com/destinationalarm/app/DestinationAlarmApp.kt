package com.destinationalarm.app

import android.app.Application
import com.destinationalarm.app.data.local.AppDatabase
import com.destinationalarm.app.data.local.TrackingPreferences
import com.destinationalarm.app.data.remote.PhotonApiService
import com.destinationalarm.app.data.repository.DestinationRepository
import com.destinationalarm.app.service.NotificationHelper
import org.osmdroid.config.Configuration
import java.io.File

class DestinationAlarmApp : Application() {

    lateinit var repository: DestinationRepository
        private set

    override fun onCreate() {
        super.onCreate()

        // Configure osmdroid without needing external storage permissions
        val osmdroidBase = File(cacheDir, "osmdroid").apply { mkdirs() }
        val osmdroidTiles = File(osmdroidBase, "tiles").apply { mkdirs() }
        Configuration.getInstance().apply {
            load(this@DestinationAlarmApp, getSharedPreferences("osmdroid_prefs", MODE_PRIVATE))
            userAgentValue = BuildConfig.APPLICATION_ID
            osmdroidBasePath = osmdroidBase
            osmdroidTileCache = osmdroidTiles
        }

        NotificationHelper.createChannels(this)

        val db = AppDatabase.getInstance(this)
        val api = PhotonApiService.create()
        val prefs = TrackingPreferences(this)
        repository = DestinationRepository(
            savedStopDao = db.savedStopDao(),
            photonApi = api,
            preferences = prefs
        )
    }
}
