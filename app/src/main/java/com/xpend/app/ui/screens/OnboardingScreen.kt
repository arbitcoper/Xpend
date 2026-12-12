package com.xpend.app.ui.screens

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.xpend.app.detection.XpendNotificationListenerService
import com.xpend.app.ui.components.XpendCard
import com.xpend.app.ui.components.XpendPill
import com.xpend.app.ui.theme.XpendColors

@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val smsGranted = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
    }
    val notifListenerGranted = remember(refreshTick) {
        isNotificationListenerEnabled(context)
    }
    val overlayGranted = remember(refreshTick) {
        Settings.canDrawOverlays(context)
    }
    val postNotifGranted = remember(refreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshTick++
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshTick++
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            XpendPill(
                text = "🛡️ PRIVATE BY DESIGN · ZERO COST",
                containerColor = XpendColors.AccentViolet.copy(alpha = 0.16f),
                contentColor = XpendColors.AccentViolet
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Pay as usual.\nExpenses, auto-detected.",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 34.sp,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "All data stays on your device. No account, no cloud sync, no ads. Grant any permissions below or skip for manual tracking.",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(20.dp))

            PermissionStepCard(
                step = "1",
                emoji = "💬",
                accent = Color(0xFF38BDF8),
                title = "Bank SMS Access (Optional)",
                subtitle = "Reads new bank & UPI SMS alerts. Non-bank messages are dropped and never saved.",
                granted = smsGranted,
                onClick = { smsLauncher.launch(Manifest.permission.RECEIVE_SMS) }
            )
            Spacer(modifier = Modifier.height(10.dp))

            PermissionStepCard(
                step = "2",
                emoji = "🔔",
                accent = Color(0xFFA855F7),
                title = "Payment Notifications (Optional)",
                subtitle = "Detects Google Pay, PhonePe, Paytm, BHIM & bank app alerts locally.",
                granted = notifListenerGranted,
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    refreshTick++
                }
            )
            Spacer(modifier = Modifier.height(10.dp))

            PermissionStepCard(
                step = "3",
                emoji = "✨",
                accent = Color(0xFFF97316),
                title = "Post-Payment Sheet (Optional)",
                subtitle = "Display over other apps to pop up a 1-tap category sheet right after payment.",
                granted = overlayGranted,
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                    )
                    refreshTick++
                }
            )
            Spacer(modifier = Modifier.height(10.dp))

            PermissionStepCard(
                step = "4",
                emoji = "📊",
                accent = Color(0xFF22C55E),
                title = "Alerts & Spending Reports",
                subtitle = "Budget pace warnings, renewal reminders & daily/weekly/monthly summaries.",
                granted = postNotifGranted,
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            )
            Spacer(modifier = Modifier.height(10.dp))

            XpendCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(XpendColors.Positive.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🔐", fontSize = 18.sp)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            "Step 5 · 100% Local Ledger Ready",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "Google Drive & local .xpend backups, CSV/Excel/PDF exports & all pro features unlocked free.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = onFinish,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(27.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text("Start Using Xpend →", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }

            Spacer(modifier = Modifier.height(8.dp))
            TextButton(
                onClick = { refreshTick++ },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("Refresh Permission Status", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PermissionStepCard(
    step: String,
    emoji: String,
    accent: Color,
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    XpendCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background((if (granted) XpendColors.Positive else accent).copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                if (granted) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = XpendColors.Positive, modifier = Modifier.size(22.dp))
                } else {
                    Text(emoji, fontSize = 18.sp)
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Step $step · $title",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(checked = granted, onCheckedChange = { onClick() })
        }
    }
}

fun isNotificationListenerEnabled(context: Context): Boolean {
    val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
    val cn = ComponentName(context, XpendNotificationListenerService::class.java).flattenToString()
    return flat.contains(cn)
}
