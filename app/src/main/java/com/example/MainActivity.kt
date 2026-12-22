package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.data.CapsuleSettingsManager
import com.example.island.IslandStateManager
import com.example.ui.screens.CapsuleSplashOverlay
import com.example.ui.screens.MainSettingsScreen
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    IslandStateManager.initialize(applicationContext)
    val settingsManager = CapsuleSettingsManager.getInstance(applicationContext)
    com.example.media.SyncedLyricsManager.initialize(applicationContext)
    com.example.media.SyncedLyricsManager.setOffsetMs(settingsManager.settings.value.lyricsOffsetMs)

    setContent {
      val settings by settingsManager.settings.collectAsState()
      MyApplicationTheme(
        darkTheme = true,
        appThemeIndex = settings.appThemeIndex,
        customSettings = settings
      ) {
        var showSplash by rememberSaveable { mutableStateOf(true) }

        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(com.example.ui.theme.AppTheme.colors.background)
        ) {
          MainSettingsScreen(
            settingsManager = settingsManager,
            modifier = Modifier.fillMaxSize()
          )

          CapsuleSplashOverlay(
            visible = showSplash,
            accentColor = settings.effectiveAccentColor,
            onFinished = { showSplash = false }
          )
        }
      }
    }
  }

  override fun onResume() {
    super.onResume()
    com.example.service.OverlayCapsuleService.tryStartOverlayService(
      context = applicationContext,
      action = com.example.service.OverlayCapsuleService.ACTION_RESTORE_CAPSULE
    )
  }
}
