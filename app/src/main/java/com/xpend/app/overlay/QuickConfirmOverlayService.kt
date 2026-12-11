package com.xpend.app.overlay

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.*
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.xpend.app.XpendApplication
import com.xpend.app.ui.theme.XpendColors
import com.xpend.app.ui.theme.XpendTheme
import com.xpend.app.util.FormatUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

class QuickConfirmOverlayService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    companion object {
        const val EXTRA_TX_ID = "extra_tx_id"
    }

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var windowManager: WindowManager? = null
    private var overlayView: ComposeView? = null

    private val pendingQueue = ArrayDeque<Long>()
    private val activeTxIdState = mutableStateOf<Long?>(null)
    private val queuedCountState = mutableIntStateOf(0)
    private val expandedState = mutableStateOf(false)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val txId = intent?.getLongExtra(EXTRA_TX_ID, -1L) ?: -1L
        if (txId <= 0L) {
            if (activeTxIdState.value == null && pendingQueue.isEmpty()) stopSelf()
            return START_NOT_STICKY
        }

        val active = activeTxIdState.value
        if (active == null) {
            activeTxIdState.value = txId
            expandedState.value = false
            ensureOverlayAttached()
        } else if (active != txId && txId !in pendingQueue) {
            pendingQueue.addLast(txId)
            queuedCountState.intValue = pendingQueue.size
        }
        return START_NOT_STICKY
    }

    private fun advanceQueueOrStop() {
        val next = pendingQueue.removeFirstOrNull()
        queuedCountState.intValue = pendingQueue.size
        if (next != null) {
            activeTxIdState.value = next
            expandedState.value = false
            overlayView?.let { v ->
                runCatching { windowManager?.updateViewLayout(v, bubbleLayoutParams()) }
            }
        } else {
            activeTxIdState.value = null
            stopSelf()
        }
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE

    private fun bubbleLayoutParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        overlayType(),
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.END or Gravity.CENTER_VERTICAL
        x = 18
    }

    private fun sheetLayoutParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        overlayType(),
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.BOTTOM }

    private fun ensureOverlayAttached() {
        if (overlayView != null) return
        val app = applicationContext as XpendApplication

        val view = ComposeView(this).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setViewTreeLifecycleOwner(this@QuickConfirmOverlayService)
            setViewTreeViewModelStoreOwner(this@QuickConfirmOverlayService)
            setViewTreeSavedStateRegistryOwner(this@QuickConfirmOverlayService)
            setContent {
                val txId = activeTxIdState.value
                val queuedCount = queuedCountState.intValue
                var expanded by expandedState
                var amountLabel by remember(txId) { mutableStateOf("₹...") }

                LaunchedEffect(txId) {
                    if (txId != null) {
                        val tx = app.database.transactionDao().getById(txId)
                        if (tx != null) {
                            amountLabel = FormatUtils.formatCompactCurrency(tx.amountPaise)
                        }
                    }
                }

                XpendTheme(darkTheme = true, useBackgroundSurface = false) {
                    if (txId != null) {
                        if (!expanded) {
                            Box(modifier = Modifier.padding(4.dp)) {
                                Column(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF14141B))
                                        .border(2.dp, XpendColors.AccentViolet, CircleShape)
                                        .clickable {
                                            expanded = true
                                            runCatching { windowManager?.updateViewLayout(this@apply, sheetLayoutParams()) }
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text("🤔", fontSize = 17.sp)
                                    Text(amountLabel, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                // Close badge
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF272732))
                                        .border(1.dp, Color(0xFF3A3A48), CircleShape)
                                        .clickable { advanceQueueOrStop() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = Color.White, modifier = Modifier.size(12.dp))
                                }
                                // Queue count badge
                                if (queuedCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(XpendColors.AccentViolet),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("+${queuedCount}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        } else {
                            QuickConfirmSheetContent(
                                txId = txId,
                                queuedCount = queuedCount,
                                repository = app.repository,
                                database = app.database,
                                onDismiss = { advanceQueueOrStop() },
                                onConfirmed = { advanceQueueOrStop() }
                            )
                        }
                    }
                }
            }
        }

        overlayView = view
        runCatching {
            windowManager?.addView(view, bubbleLayoutParams())
        }.onFailure {
            val fallbackId = activeTxIdState.value ?: return
            val fallback = Intent(this, QuickConfirmActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(EXTRA_TX_ID, fallbackId)
            }
            startActivity(fallback)
            stopSelf()
        }
    }

    private fun removeOverlay() {
        overlayView?.let { runCatching { windowManager?.removeView(it) } }
        overlayView = null
    }

    override fun onDestroy() {
        removeOverlay()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
