package com.feldman.clock.ui.settings.pages

import android.app.Application
import android.app.NotificationManager
import android.os.Build
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.feldman.clock.bedtime.BedtimeConfig
import com.feldman.clock.bedtime.BedtimeController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BedtimeSettingsViewModel(application: Application) : AndroidViewModel(application) {
    var config by mutableStateOf(BedtimeController.config(application))
        private set
    var status by mutableStateOf(Bundle())
        private set
    var active by mutableStateOf(false)
        private set
    var policyAccess by mutableStateOf(
        application.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted
    )
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var busy = false

    fun refresh() {
        if (busy) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { BedtimeController.status(getApplication()) }
            if (busy) return@launch
            status = result
            config = BedtimeController.config(getApplication())
            policyAccess = getApplication<Application>().getSystemService(NotificationManager::class.java)
                .isNotificationPolicyAccessGranted
            active = BedtimeController.active(getApplication())
        }
    }

    fun change(next: BedtimeConfig) {
        if (Build.VERSION.SDK_INT >= 35) update {
            BedtimeController.update(getApplication(), next)
        }
    }

    fun changeActive(value: Boolean) {
        if (Build.VERSION.SDK_INT >= 35) update {
            BedtimeController.setActive(getApplication(), value)
        }
    }

    private fun update(action: () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { action() }
                config = BedtimeController.config(getApplication())
                active = BedtimeController.active(getApplication())
                error = null
            } catch (e: Exception) {
                error = e.message ?: "Could not update Bedtime"
            } finally {
                busy = false
            }
        }
    }
}
