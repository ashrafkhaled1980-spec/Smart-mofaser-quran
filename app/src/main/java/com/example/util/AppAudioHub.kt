package com.example.util

import android.content.Context
import com.example.data.network.RecitationOfflineRepository

/**
 * Shared application-level audio hub so MainViewModel, QuranRecitationService,
 * and AdhanForegroundService observe and control the exact same playback engine.
 */
object AppAudioHub {
    @Volatile
    private var audioHelperInstance: AudioManagerHelper? = null

    @Volatile
    private var recitationRepoInstance: RecitationOfflineRepository? = null

    fun getAudioHelper(context: Context): AudioManagerHelper {
        return audioHelperInstance ?: synchronized(this) {
            audioHelperInstance ?: AudioManagerHelper(context.applicationContext).also {
                audioHelperInstance = it
            }
        }
    }

    fun getRecitationRepo(context: Context): RecitationOfflineRepository {
        return recitationRepoInstance ?: synchronized(this) {
            recitationRepoInstance ?: RecitationOfflineRepository(context.applicationContext).also {
                recitationRepoInstance = it
            }
        }
    }
}
