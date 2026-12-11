package com.xpend.app.overlay

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.xpend.app.XpendApplication
import com.xpend.app.ui.theme.XpendTheme

class QuickConfirmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val txId = intent.getLongExtra(QuickConfirmOverlayService.EXTRA_TX_ID, -1L)
        if (txId <= 0L) {
            finish()
            return
        }
        val app = applicationContext as XpendApplication
        setContent {
            XpendTheme(darkTheme = true, useBackgroundSurface = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { finish() },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    QuickConfirmSheetContent(
                        txId = txId,
                        repository = app.repository,
                        database = app.database,
                        onDismiss = { finish() },
                        onConfirmed = { finish() }
                    )
                }
            }
        }
    }
}
