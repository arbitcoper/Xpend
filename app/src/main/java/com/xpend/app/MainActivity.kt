package com.xpend.app

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xpend.app.data.prefs.ThemeMode
import com.xpend.app.ui.XpendViewModel
import com.xpend.app.ui.components.AutoShrinkText
import com.xpend.app.ui.screens.*
import com.xpend.app.ui.theme.XpendColors
import com.xpend.app.ui.theme.XpendTheme
import com.xpend.app.widget.XpendWidgetProvider

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val openAddFromWidget = intent?.getBooleanExtra(XpendWidgetProvider.EXTRA_OPEN_ADD, false) == true

        setContent {
            val vm: XpendViewModel = viewModel()
            val settings by vm.settings.collectAsState()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            var unlocked by remember(settings.biometricLock) {
                mutableStateOf(!settings.biometricLock)
            }

            LaunchedEffect(settings.keepBackgroundMonitor) {
                if (settings.keepBackgroundMonitor) {
                    runCatching { com.xpend.app.detection.BackgroundMonitorService.start(this@MainActivity) }
                }
            }

            LaunchedEffect(settings.biometricLock) {
                if (settings.biometricLock && !unlocked) {
                    promptBiometric(
                        onSuccess = { unlocked = true },
                        onFallback = { unlocked = true }
                    )
                }
            }

            XpendTheme(darkTheme = darkTheme) {
                if (!unlocked) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Button(onClick = {
                            promptBiometric(
                                onSuccess = { unlocked = true },
                                onFallback = { unlocked = true }
                            )
                        }) {
                            Text("🔐 Unlock Xpend")
                        }
                    }
                } else if (!settings.onboardingDone) {
                    OnboardingScreen(onFinish = { vm.completeOnboarding() })
                } else {
                    XpendMainShell(vm = vm, openAddImmediately = openAddFromWidget)
                }
            }
        }
    }

    private fun promptBiometric(onSuccess: () -> Unit, onFallback: () -> Unit) {
        val manager = BiometricManager.from(this)
        val canAuth = manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            onFallback()
            return
        }
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Xpend")
            .setSubtitle("Verify your identity to view your local ledger")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
        prompt.authenticate(info)
    }
}

@Composable
private fun XpendMainShell(vm: XpendViewModel, openAddImmediately: Boolean) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 5 })
    val scope = rememberCoroutineScope()
    var moreSubRoute by remember { mutableStateOf<String?>(null) }
    var consumeAdd by remember { mutableStateOf(openAddImmediately) }
    val reviewCount by vm.needsReviewCount.collectAsState()

    // System Back Button: pop sub-screen first, then return to Activity tab before allowing exit
    BackHandler(enabled = moreSubRoute != null) {
        moreSubRoute = null
    }
    BackHandler(enabled = moreSubRoute == null && pagerState.currentPage != 0) {
        scope.launch { pagerState.scrollToPage(0) }
    }

    AnimatedContent(
        targetState = moreSubRoute,
        transitionSpec = {
            if (targetState != null) {
                (slideInHorizontally(tween(240)) { it / 5 } + fadeIn(tween(220)))
                    .togetherWith(fadeOut(tween(150)))
            } else {
                fadeIn(tween(220))
                    .togetherWith(slideOutHorizontally(tween(200)) { it / 5 } + fadeOut(tween(150)))
            }
        },
        label = "shell_transition"
    ) { activeSubRoute ->
        if (activeSubRoute != null) {
            Scaffold { inner ->
                Box(modifier = Modifier.fillMaxSize().padding(inner).imePadding()) {
                    when (activeSubRoute) {
                        "people" -> PeopleAndSplitsScreen(vm = vm, onBack = { moreSubRoute = null })
                        "recurring" -> RecurringAndSubsScreen(vm = vm, onBack = { moreSubRoute = null })
                        "goals" -> GoalsScreen(vm = vm, onBack = { moreSubRoute = null })
                        "rules" -> MerchantRulesAndCategoriesScreen(vm = vm, onBack = { moreSubRoute = null })
                        "starred" -> StarredScreen(vm = vm, onBack = { moreSubRoute = null })
                        "trash" -> TrashScreen(vm = vm, onBack = { moreSubRoute = null })
                        "export" -> ExportScreen(vm = vm, onBack = { moreSubRoute = null })
                        "backup" -> BackupScreen(vm = vm, onBack = { moreSubRoute = null })
                        "settings" -> SettingsScreen(
                            vm = vm,
                            onBack = { moreSubRoute = null },
                            onOpenOnboarding = {
                                moreSubRoute = null
                                vm.updateSettings { it.copy(onboardingDone = false) }
                            }
                        )
                        "privacy" -> PrivacyScreen(onBack = { moreSubRoute = null })
                    }
                }
            }
        } else {
            Scaffold(
                bottomBar = {
                    XpendBottomNavBar(
                        selectedTab = pagerState.currentPage,
                        reviewCount = reviewCount,
                        onSelectTab = { idx -> scope.launch { pagerState.scrollToPage(idx) } }
                    )
                }
            ) { inner ->
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize().padding(inner)
                ) { tab ->
                    when (tab) {
                        0 -> ActivityScreen(vm = vm, openAddImmediately = consumeAdd, onAddConsumed = { consumeAdd = false })
                        1 -> ReportsScreen(vm = vm)
                        2 -> PeopleAndSplitsScreen(vm = vm)
                        3 -> MoneyHubScreen(vm = vm)
                        4 -> MoreHubScreen(vm = vm, onNavigate = { moreSubRoute = it })
                    }
                }
            }
        }
    }
}

@Composable
private fun MoneyHubScreen(vm: XpendViewModel) {
    var segment by remember { mutableIntStateOf(0) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("🏦 Accounts & Cards", "🎯 Budgets").forEachIndexed { idx, label ->
                    val selected = segment == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) XpendColors.AccentViolet.copy(alpha = 0.16f)
                                else androidx.compose.ui.graphics.Color.Transparent
                            )
                            .clickable { segment = idx }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AutoShrinkText(
                            text = label,
                            initialFontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) XpendColors.AccentViolet else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        Box(modifier = Modifier.weight(1f)) {
            if (segment == 0) AccountsScreen(vm = vm) else BudgetsScreen(vm = vm)
        }
    }
}

@Composable
private fun XpendBottomNavBar(
    selectedTab: Int,
    reviewCount: Int,
    onSelectTab: (Int) -> Unit
) {
    val items: List<Triple<String, ImageVector, Int>> = listOf(
        Triple("Activity", Icons.AutoMirrored.Filled.ReceiptLong, reviewCount),
        Triple("Reports", Icons.Default.PieChart, 0),
        Triple("People", Icons.Default.Group, 0),
        Triple("Money", Icons.Default.AccountBalance, 0),
        Triple("More", Icons.Default.Menu, 0)
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            tonalElevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { idx, (label, icon, badge) ->
                    val selected = selectedTab == idx
                    val fg = if (selected) XpendColors.AccentViolet else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (selected) XpendColors.AccentViolet.copy(alpha = 0.14f) else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable { onSelectTab(idx) }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        BadgedBox(badge = {
                            if (badge > 0) Badge { Text(badge.toString()) }
                        }) {
                            Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = fg,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
