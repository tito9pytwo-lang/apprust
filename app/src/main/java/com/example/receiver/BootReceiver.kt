package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.example.data.CapsuleSettingsManager
import com.example.island.IslandStateManager
import com.example.service.FloatingCapsuleService
import com.example.service.OverlayCapsuleService

class BootReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
      val settings = CapsuleSettingsManager.getInstance(context).settings.value
      if (!settings.serviceEnabled) return
      IslandStateManager.initialize(context)
      if (!FloatingCapsuleService.isConnected.value && Settings.canDrawOverlays(context)) {
        OverlayCapsuleService.tryStartOverlayService(
          context = context,
          action = OverlayCapsuleService.ACTION_RESTORE_CAPSULE,
          fromBootCompleted = true
        )
      }
    }
  }
}
