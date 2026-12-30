package com.tuapp.radarcharger

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.core.content.ContextCompat

class ChargeTriggerActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val shouldStop = intent?.getBooleanExtra("stop_service", false) == true
        val svcIntent = Intent(this, ChargingOverlayService::class.java).apply {
            putExtra(ChargingOverlayService.EXTRA_POWER_CONNECTED, !shouldStop)
            putExtra(ChargingOverlayService.EXTRA_TRIGGER_RADAR, !shouldStop)
        }

        if (shouldStop) {
            stopService(svcIntent)
        } else if (HudPrefs.isOverlayEnabled(this)) {
            try {
                ContextCompat.startForegroundService(this, svcIntent)
            } catch (_: Exception) {
            }
        }

        finish()
        overridePendingTransition(0, 0)
    }
}

        }

        finish()
        overridePendingTransition(0, 0)
    }
}
