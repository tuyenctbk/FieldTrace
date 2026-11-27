package com.example.util

import android.content.Context
import com.example.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Tracks local installed app version state without simulated update prompts.
 */
object UpdateCheckerManager {

    private val _isUpdateAvailable = MutableStateFlow(false)
    val isUpdateAvailable: StateFlow<Boolean> = _isUpdateAvailable

    private val _latestVersionName = MutableStateFlow(BuildConfig.VERSION_NAME)
    val latestVersionName: StateFlow<String> = _latestVersionName

    fun checkForUpdates(context: Context) {
        try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            _latestVersionName.value = pInfo.versionName ?: BuildConfig.VERSION_NAME
            _isUpdateAvailable.value = false
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun dismissUpdateNotice() {
        _isUpdateAvailable.value = false
    }
}
