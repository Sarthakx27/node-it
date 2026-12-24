package com.nodeit.app.ui

import android.app.Activity
import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nodeit.app.BuildConfig
import com.nodeit.app.NodeItApp
import com.nodeit.app.update.Release
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class UpdateViewModel(application: Application) : AndroidViewModel(application) {
    private val updates = (application as NodeItApp).updates
    private var postponed = 0

    /** The newer version on offer, or null when there is none. */
    var release by mutableStateOf<Release?>(null)
        private set
    /** Null unless a download is running. */
    var progress by mutableStateOf<Float?>(null)
        private set
    var failed by mutableStateOf(false)
        private set

    fun check() {
        if (progress != null) return
        viewModelScope.launch {
            try {
                val latest = withContext(Dispatchers.IO) { updates.latest() }
                release = latest.takeIf { it.versionCode > BuildConfig.VERSION_CODE && it.versionCode != postponed }
            } catch (e: Exception) {
                Log.w("UpdateViewModel", "Checking for updates failed", e)
            }
        }
    }

    fun later() {
        postponed = release?.versionCode ?: 0
        release = null
    }

    fun install(activity: Activity) {
        val release = release ?: return
        if (progress != null) return
        progress = 0f
        failed = false
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { updates.download(release) { progress = it } }
                activity.startActivity(updates.installIntent(release))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("UpdateViewModel", "Update failed", e)
                failed = true
            } finally {
                progress = null
            }
        }
    }
}
