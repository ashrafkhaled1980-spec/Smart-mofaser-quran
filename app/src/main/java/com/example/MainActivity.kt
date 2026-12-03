package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.AppLanguage
import com.example.ui.AppTab
import com.example.ui.MainViewModel
import com.example.ui.UiStrings
import com.example.ui.screens.AyahStudioScreen
import com.example.ui.screens.MuadhinScreen
import com.example.ui.screens.MushafScreen
import com.example.ui.screens.QiblaAdhkarScreen
import com.example.ui.screens.ScholarChatScreen
import com.example.notifications.PrayerAlarmReceiver
import com.example.ui.stringsFor
import com.example.ui.theme.MuadhinMushafTheme
import com.example.util.configureAppCheck

class MainActivity : ComponentActivity() {
    private var activeViewModel: MainViewModel? = null
    private var screenOffReceiver: android.content.BroadcastReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)
        PrayerAlarmReceiver.ensureChannels(this)
        com.example.notifications.SalawatAlarmReceiver.ensureSalawatChannel(this)
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        registerAdhanScreenOffReceiver()

        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()
            activeViewModel = viewModel
            LaunchedEffect(Unit) {
                applyLaunchIntent(viewModel, intent)
            }
            val prefs by viewModel.prefs.collectAsStateWithLifecycle()
            val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
            val mushafStudyMode by viewModel.mushafStudyMode.collectAsStateWithLifecycle()
            val layoutDirection = if (prefs.language == AppLanguage.AR) {
                LayoutDirection.Rtl
            } else {
                LayoutDirection.Ltr
            }
            val strings = stringsFor(prefs.language)

            CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                MuadhinMushafTheme(darkTheme = prefs.isDarkTheme) {
                    MainAppShell(
                        viewModel = viewModel,
                        activeTab = activeTab,
                        isFullMushafMode = activeTab == AppTab.MUSHAF && !mushafStudyMode,
                        isArabic = prefs.language == AppLanguage.AR,
                        lastReadPage = prefs.lastReadPage,
                        strings = strings
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        screenOffReceiver?.let { receiver ->
            try {
                unregisterReceiver(receiver)
            } catch (_: Exception) {
            }
        }
        screenOffReceiver = null
        super.onDestroy()
    }

    private fun registerAdhanScreenOffReceiver() {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
                if (intent?.action == android.content.Intent.ACTION_SCREEN_OFF) {
                    stopActiveAdhanOnly()
                }
            }
        }
        screenOffReceiver = receiver
        androidx.core.content.ContextCompat.registerReceiver(
            this,
            receiver,
            android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF),
            androidx.core.content.ContextCompat.RECEIVER_EXPORTED
        )
    }

    private fun stopActiveAdhanOnly(): Boolean {
        var stopped = false
        if (activeViewModel?.audioHelper?.isAdhanPlaying() == true) {
            activeViewModel?.audioHelper?.stopAll()
            stopped = true
        }
        if (com.example.notifications.AdhanForegroundService.isAdhanActive) {
            val serviceIntent = android.content.Intent(
                this,
                com.example.notifications.AdhanForegroundService::class.java
            ).apply {
                action = com.example.notifications.AdhanForegroundService.ACTION_STOP
            }
            try {
                startService(serviceIntent)
            } catch (_: Exception) {
            }
            stopped = true
        }
        return stopped
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureAppCheck(this, intent)
        activeViewModel?.let { applyLaunchIntent(it, intent) }
    }

    private fun applyLaunchIntent(viewModel: MainViewModel, launchIntent: android.content.Intent?) {
        if (launchIntent == null) return
        if (launchIntent.getBooleanExtra(com.example.notifications.QuranRecitationService.EXTRA_OPEN_MUSHAF, false)) {
            launchIntent.removeExtra(com.example.notifications.QuranRecitationService.EXTRA_OPEN_MUSHAF)
            viewModel.selectTab(AppTab.MUSHAF)
            return
        }
        val tabRoute = launchIntent.getStringExtra(EXTRA_OPEN_TAB) ?: return
        launchIntent.removeExtra(EXTRA_OPEN_TAB)
        val targetTab = AppTab.entries.find { it.route == tabRoute } ?: return
        if (targetTab == AppTab.MUSHAF) {
            val page = launchIntent.getIntExtra(EXTRA_OPEN_MUSHAF_PAGE, -1)
            launchIntent.removeExtra(EXTRA_OPEN_MUSHAF_PAGE)
            if (page in 1..604) {
                viewModel.setMushafStudyMode(false)
                viewModel.openPageInMushaf(page)
                return
            }
        }
        viewModel.selectTab(targetTab)
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN ||
            keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP ||
            keyCode == android.view.KeyEvent.KEYCODE_VOLUME_MUTE
        ) {
            // Only silence Adhan with hardware volume keys; never interrupt Quran recitation or Tafsir audio
            if (stopActiveAdhanOnly()) {
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    companion object {
        const val EXTRA_OPEN_TAB = "extra_open_tab"
        const val EXTRA_OPEN_MUSHAF_PAGE = "extra_open_mushaf_page"
    }
}

private data class NavItemData(
    val tab: AppTab,
    val label: String,
    val tag: String
)

@Composable
private fun MainAppShell(
    viewModel: MainViewModel,
    activeTab: AppTab,
    isFullMushafMode: Boolean,
    isArabic: Boolean,
    lastReadPage: Int,
    strings: UiStrings
) {
    BackHandler(enabled = activeTab != AppTab.MUADHIN) {
        viewModel.selectTab(AppTab.MUADHIN)
    }

    val navItems = listOf(
        NavItemData(AppTab.MUADHIN, strings.navMuadhin, "nav_muadhin"),
        NavItemData(AppTab.MUSHAF, strings.navMushaf, "nav_mushaf"),
        NavItemData(AppTab.QIBLA_ADHKAR, strings.navQiblaAdhkar, "nav_qibla_adhkar"),
        NavItemData(AppTab.AI_SCHOLAR, strings.navScholar, "nav_ai_scholar"),
        NavItemData(AppTab.AYAH_STUDIO, strings.navStudio, "nav_ayah_studio")
    )

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (!isFullMushafMode) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Top Brand Header Row (responsive for phones and tablets)
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val isCompactPhone = maxWidth < 430.dp
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = if (isCompactPhone) 12.dp else 16.dp,
                                        vertical = if (isCompactPhone) 8.dp else 10.dp
                                    ),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.appTitle,
                                    style = if (isCompactPhone) {
                                        MaterialTheme.typography.titleMedium
                                    } else {
                                        MaterialTheme.typography.titleLarge
                                    },
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(if (isCompactPhone) 6.dp else 8.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(if (isCompactPhone) 6.dp else 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { viewModel.toggleLanguage() },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(
                                            horizontal = if (isCompactPhone) 8.dp else 10.dp,
                                            vertical = 6.dp
                                        ),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier
                                            .heightIn(min = 36.dp)
                                            .testTag("language_toggle_button")
                                    ) {
                                        Text(
                                            text = if (isArabic) "EN" else "عربي",
                                            style = if (isCompactPhone) {
                                                MaterialTheme.typography.labelMedium
                                            } else {
                                                MaterialTheme.typography.labelLarge
                                            },
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            Icons.Rounded.Translate,
                                            contentDescription = null,
                                            modifier = Modifier.size(if (isCompactPhone) 15.dp else 16.dp)
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            viewModel.setMushafStudyMode(false)
                                            viewModel.openPageInMushaf(lastReadPage)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(
                                            horizontal = if (isCompactPhone) 10.dp else 12.dp,
                                            vertical = 6.dp
                                        ),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 36.dp)
                                            .testTag("header_continue_reading_button")
                                    ) {
                                        Text(
                                            text = strings.continueReading,
                                            style = if (isCompactPhone) {
                                                MaterialTheme.typography.labelMedium
                                            } else {
                                                MaterialTheme.typography.labelLarge
                                            },
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                        // Sleek Horizontal Navigation Tabs with Emerald Underline
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            navItems.forEach { item ->
                                val selected = activeTab == item.tab
                                Column(
                                    modifier = Modifier
                                        .clickable { viewModel.selectTab(item.tab) }
                                        .padding(top = 10.dp)
                                        .testTag(item.tag),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .height(2.5.dp)
                                            .width(if (selected) 72.dp else 0.dp)
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                                RoundedCornerShape(2.dp)
                                            )
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    }
                }
            }
        }
    ) { innerPadding ->
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            color = MaterialTheme.colorScheme.background
        ) {
            when (activeTab) {
                AppTab.MUADHIN -> MuadhinScreen(viewModel = viewModel, strings = strings)
                AppTab.MUSHAF -> MushafScreen(viewModel = viewModel, strings = strings)
                AppTab.QIBLA_ADHKAR -> QiblaAdhkarScreen(viewModel = viewModel, strings = strings)
                AppTab.AI_SCHOLAR -> ScholarChatScreen(viewModel = viewModel, strings = strings)
                AppTab.AYAH_STUDIO -> AyahStudioScreen(viewModel = viewModel, strings = strings)
            }
        }
    }
}
