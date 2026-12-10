package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.core.content.ContextCompat
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AyahEntity
import com.example.data.model.AppLanguage
import com.example.data.model.BookmarkType
import com.example.data.model.QuranReciter
import com.example.data.model.TafsirType
import com.example.data.network.OfflineDownloadState
import com.example.data.seed.QuranMetadata
import com.example.ui.AppTab
import com.example.ui.MainViewModel
import com.example.ui.UiStrings
import com.example.ui.components.RecitationsBottomSheet
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.MushafBorderGold
import com.example.ui.theme.MushafHighlightWarm
import com.example.ui.theme.MushafInkDark
import com.example.ui.theme.MushafPaperCream
import com.example.ui.theme.UthmanicHafsFontFamily
import com.example.util.ArabicNormalizer
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private data class SolvedMushafLayout(
    val fontSizeSp: Float,
    val lineHeightSp: Float,
    val textWidthPx: Int
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MushafScreen(
    viewModel: MainViewModel,
    strings: UiStrings,
    modifier: Modifier = Modifier
) {
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val currentPage by viewModel.currentMushafPage.collectAsStateWithLifecycle()
    val pageAyahs by viewModel.currentPageAyahs.collectAsStateWithLifecycle()
    val pagesCache by viewModel.pagesCache.collectAsStateWithLifecycle()
    val studySurah by viewModel.currentStudySurah.collectAsStateWithLifecycle()
    val studyAyahs by viewModel.currentStudySurahAyahs.collectAsStateWithLifecycle()
    val cachedPageCount by viewModel.cachedPageCount.collectAsStateWithLifecycle()
    val downloadState by viewModel.offlineDownloadState.collectAsStateWithLifecycle()
    val reciterStatsMap by viewModel.reciterStatsMap.collectAsStateWithLifecycle()
    val recitationDownloadState by viewModel.recitationDownloadState.collectAsStateWithLifecycle()
    val currentlyPlayingAyah by viewModel.currentlyPlayingAyah.collectAsStateWithLifecycle()
    val recitationStatusMessage by viewModel.recitationStatusMessage.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val isAudioPlaying by viewModel.audioHelper.isPlaying.collectAsStateWithLifecycle()
    val activeSpeechId by viewModel.audioHelper.activeSpeechId.collectAsStateWithLifecycle()
    val isAudioPaused by viewModel.isAudioPaused.collectAsStateWithLifecycle()
    val isRecitationActive = currentlyPlayingAyah != null && (isAudioPlaying || isAudioPaused)
    val isStudyMode by viewModel.mushafStudyMode.collectAsStateWithLifecycle()

    val context = androidx.compose.ui.platform.LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Keep screen awake only while actively reading in Mushaf; restore normal timeout on exit, tab change, pause, or lock
    DisposableEffect(lifecycleOwner, view, context) {
        val window = context.findActivity()?.window
        fun setKeepAwake(keepAwake: Boolean) {
            view.keepScreenOn = keepAwake
            if (keepAwake) {
                window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        setKeepAwake(true)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> setKeepAwake(true)
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> setKeepAwake(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            setKeepAwake(false)
        }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }
    fun ensureNotificationControlPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val isArabic = prefs.language == AppLanguage.AR
    val selectedReciter = prefs.selectedReciter
    val generatingEnglishKeys by viewModel.generatingEnglishTafsirKeys.collectAsStateWithLifecycle()
    var selectedAyah by remember { mutableStateOf<AyahEntity?>(null) }
    val liveSelectedAyah = selectedAyah?.let { sel ->
        pageAyahs.find { it.surahNumber == sel.surahNumber && it.ayahNumber == sel.ayahNumber }
            ?: studyAyahs.find { it.surahNumber == sel.surahNumber && it.ayahNumber == sel.ayahNumber }
            ?: sel
    }
    var activeTafsir by rememberSaveable { mutableStateOf(TafsirType.MUYASSAR) }
    var tafsirFontSize by rememberSaveable { mutableFloatStateOf(17f) }

    // Double-tap zoom state for Mushaf book pages (persists while turning pages)
    var isPageZoomed by rememberSaveable { mutableStateOf(false) }

    var showMenuSheet by rememberSaveable { mutableStateOf(false) }
    var showBookmarksSheet by rememberSaveable { mutableStateOf(false) }
    var showSurahIndex by rememberSaveable { mutableStateOf(false) }
    var showJuzIndex by rememberSaveable { mutableStateOf(false) }
    var showSearchDialog by rememberSaveable { mutableStateOf(false) }
    var showOfflineDialog by rememberSaveable { mutableStateOf(false) }
    var showPageJumpDialog by rememberSaveable { mutableStateOf(false) }
    var showRecitationsSheet by rememberSaveable { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(recitationStatusMessage) {
        val msg = recitationStatusMessage
        if (!msg.isNullOrBlank()) {
            statusBanner = msg
            viewModel.clearRecitationStatusMessage()
        }
    }

    LaunchedEffect(currentPage, isArabic) {
        if (!isArabic) {
            viewModel.ensureEnglishForPage(currentPage)
        }
    }

    LaunchedEffect(studySurah, isStudyMode, isArabic) {
        if (!isArabic && isStudyMode) {
            viewModel.ensureEnglishForSurah(studySurah)
        }
    }

    LaunchedEffect(liveSelectedAyah?.surahNumber, liveSelectedAyah?.ayahNumber, activeTafsir, isArabic) {
        if (!isArabic && liveSelectedAyah != null) {
            viewModel.ensureEnglishTafsir(liveSelectedAyah, activeTafsir)
        }
    }

    val pagerState = rememberPagerState(
        initialPage = (currentPage - 1).coerceIn(0, 603),
        pageCount = { 604 }
    )
    val sharedTextMeasurer = rememberTextMeasurer(cacheSize = 64)
    val solvedLayoutCache = remember {
        object : LinkedHashMap<String, SolvedMushafLayout>(64, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, SolvedMushafLayout>?
            ): Boolean = size > 64
        }
    }
    val bookmarkedPages = remember(bookmarks) {
        bookmarks.mapTo(HashSet()) { it.pageNumber }
    }
    var lastSyncedPagerPage by remember { mutableIntStateOf(currentPage) }

    BackHandler(enabled = selectedAyah != null || isStudyMode) {
        if (selectedAyah != null) {
            selectedAyah = null
        } else if (isStudyMode) {
            viewModel.setMushafStudyMode(false)
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.targetPage }
            .distinctUntilChanged()
            .collect { targetIdx ->
                viewModel.preloadPagesAround(targetIdx + 1)
            }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settledIdx ->
                val newPage = settledIdx + 1
                lastSyncedPagerPage = newPage
                if (newPage != currentPage) {
                    selectedAyah = null
                    viewModel.openPageInMushaf(newPage)
                }
            }
    }

    LaunchedEffect(currentPage) {
        val target = (currentPage - 1).coerceIn(0, 603)
        if (currentPage == lastSyncedPagerPage) {
            return@LaunchedEffect
        }
        lastSyncedPagerPage = currentPage
        if (pagerState.currentPage != target) {
            if (abs(pagerState.currentPage - target) <= 2) {
                pagerState.animateScrollToPage(target)
            } else {
                pagerState.scrollToPage(target)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (!isStudyMode) {
            // Full-Screen Ornate Cream Parchment Mushaf (matching Screenshots 2 & 3)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MushafPaperCream)
            ) {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    key = { it },
                    userScrollEnabled = true,
                    modifier = Modifier.fillMaxSize()
                ) { pageIdx ->
                    val pageNum = pageIdx + 1
                    val cachedAyahs = pagesCache[pageNum]
                    val ayahsForPage = when {
                        pageNum == currentPage && pageAyahs.firstOrNull()?.pageNumber == pageNum -> pageAyahs
                        !cachedAyahs.isNullOrEmpty() -> cachedAyahs
                        pageNum == currentPage && pageAyahs.isEmpty() -> emptyList()
                        else -> emptyList()
                    }
                    val isBookmarked = pageNum in bookmarkedPages
                    val pageSelectedAyah = liveSelectedAyah?.takeIf { it.pageNumber == pageNum }
                    val pagePlayingAyah = currentlyPlayingAyah?.takeIf { pair ->
                        ayahsForPage.any { it.surahNumber == pair.first && it.ayahNumber == pair.second }
                    }
                    MushafOrnateBookPage(
                        pageNumber = pageNum,
                        ayahs = ayahsForPage,
                        selectedAyah = pageSelectedAyah,
                        currentlyPlayingAyah = pagePlayingAyah,
                        selectedReciter = selectedReciter,
                        isAudioPlaying = isRecitationActive,
                        isBookmarked = isBookmarked,
                        isZoomed = isPageZoomed,
                        isArabic = isArabic,
                        strings = strings,
                        textMeasurer = sharedTextMeasurer,
                        solvedLayoutCache = solvedLayoutCache,
                        onToggleZoom = { isPageZoomed = !isPageZoomed },
                        onAyahTap = { ayah ->
                            selectedAyah = ayah
                            viewModel.saveLastReadAyah(ayah)
                        },
                        onHomeClick = { viewModel.selectTab(AppTab.MUADHIN) },
                        onLanguageToggle = { viewModel.toggleLanguage() },
                        onSearchClick = { showSearchDialog = true },
                        onBookmarksClick = { showBookmarksSheet = true },
                        onPlayPageToggle = {
                            if (isRecitationActive) {
                                viewModel.stopRecitation()
                            } else {
                                ensureNotificationControlPermission()
                                viewModel.playAyahList(ayahsForPage.ifEmpty { pageAyahs })
                            }
                        },
                        onRecitersClick = { showRecitationsSheet = true },
                        onMenuClick = { showMenuSheet = true },
                        onPageNumberClick = { showPageJumpDialog = true },
                        onDownloadPrompt = { showOfflineDialog = true }
                    )
                }
            }
        } else {
            // Study & Tafsir Mode
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = false,
                        onClick = { viewModel.setMushafStudyMode(false) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) {
                        Text(strings.mushafModePage)
                    }
                    SegmentedButton(
                        selected = true,
                        onClick = { },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) {
                        Text(strings.mushafModeStudy)
                    }
                }

                StudyAndTafsirView(
                    surahNumber = studySurah,
                    ayahs = studyAyahs,
                    currentlyPlayingAyah = currentlyPlayingAyah,
                    activeTafsir = activeTafsir,
                    tafsirFontSize = tafsirFontSize,
                    selectedReciter = selectedReciter,
                    isAudioPlaying = isRecitationActive,
                    isAyahTafsirSpeaking = { ayah ->
                        isAudioPlaying && activeSpeechId == viewModel.tafsirSpeechId(ayah, activeTafsir)
                    },
                    isArabic = isArabic,
                    strings = strings,
                    onSelectSurah = { showSurahIndex = true },
                    onSwitchTafsir = { activeTafsir = it },
                    onFontDelta = { delta ->
                        tafsirFontSize = (tafsirFontSize + delta).coerceIn(14f, 28f)
                    },
                    onPlaySurahToggle = {
                        if (isRecitationActive) {
                            viewModel.stopRecitation()
                        } else {
                            ensureNotificationControlPermission()
                            viewModel.playAyahList(studyAyahs)
                        }
                    },
                    onOpenReciters = { showRecitationsSheet = true },
                    onAyahTap = { ayah ->
                        selectedAyah = ayah
                        viewModel.saveLastReadAyah(ayah)
                    },
                    onSpeakAyahTafsir = { ayah ->
                        viewModel.toggleTafsirSpeechForAyah(ayah, activeTafsir, isArabic = isArabic)
                    },
                    onDownloadPrompt = { showOfflineDialog = true },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Floating Mini Recitation Player (Play/Pause, Prev, Next, Stop) synced with Notification Shade
        AnimatedVisibility(
            visible = isRecitationActive && selectedAyah == null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (isStudyMode) 12.dp else 40.dp, start = 14.dp, end = 14.dp)
        ) {
            val activePair = currentlyPlayingAyah
            val playingSurah = activePair?.let { QuranMetadata.surahByNumber(it.first) }
            Surface(
                color = EmeraldPrimary.copy(alpha = 0.96f),
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .testTag("recitation_mini_player")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (activePair != null && playingSurah != null) {
                                if (isArabic) {
                                    "سُورَةُ ${playingSurah.nameAr} • الآية ${ArabicNormalizer.toArabicDigits(activePair.second)}"
                                } else {
                                    "${playingSurah.nameEn} • Ayah ${activePair.second}"
                                }
                            } else {
                                if (isArabic) "تلاوة متصلة" else "Continuous Recitation"
                            },
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = if (isAudioPaused) {
                                if (isArabic) "${selectedReciter.shortNameAr} • متوقف مؤقتاً" else "${selectedReciter.shortNameEn} • Paused"
                            } else {
                                if (isArabic) selectedReciter.nameAr else selectedReciter.nameEn
                            },
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { viewModel.skipToPreviousAyah() },
                            modifier = Modifier.size(40.dp).testTag("mini_player_prev")
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White)
                        }
                        IconButton(
                            onClick = { viewModel.pauseOrResumeRecitation() },
                            modifier = Modifier.size(44.dp).testTag("mini_player_play_pause")
                        ) {
                            Icon(
                                if (isAudioPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = if (isAudioPaused) "Resume" else "Pause",
                                tint = Color.White
                            )
                        }
                        IconButton(
                            onClick = { viewModel.skipToNextAyah() },
                            modifier = Modifier.size(40.dp).testTag("mini_player_next")
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White)
                        }
                        IconButton(
                            onClick = { viewModel.stopRecitation() },
                            modifier = Modifier.size(40.dp).testTag("mini_player_stop")
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = "Stop", tint = Color(0xFFFFD5D5))
                        }
                    }
                }
            }
        }

        // Status Feedback Toast Banner
        if (statusBanner != null) {
            Surface(
                color = EmeraldPrimary,
                shape = RoundedCornerShape(12.dp),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 60.dp, start = 20.dp, end = 20.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(statusBanner!!, color = Color.White, style = MaterialTheme.typography.labelLarge)
                    IconButton(onClick = { statusBanner = null }, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Docked Floating Bottom Tafsir Bar (matching Screenshot 3 — keeps highlighted verse visible above!)
        AnimatedVisibility(
            visible = liveSelectedAyah != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            liveSelectedAyah?.let { ayah ->
                val surah = QuranMetadata.surahByNumber(ayah.surahNumber)
                val enKey = "${ayah.surahNumber}:${ayah.ayahNumber}:${activeTafsir.name}"
                val isGeneratingEnTafsir = !isArabic && generatingEnglishKeys.contains(enKey)
                val tafsirBody = if (isArabic) {
                    if (activeTafsir == TafsirType.MUYASSAR) ayah.tafsirMuyassar else ayah.tafsirTantawi
                } else {
                    val enTafsir = if (activeTafsir == TafsirType.MUYASSAR) {
                        ayah.tafsirMuyassarEn
                    } else {
                        ayah.tafsirTantawiEn
                    }
                    when {
                        enTafsir.isNotBlank() -> enTafsir
                        isGeneratingEnTafsir -> ayah.textEn.ifBlank { "Preparing English Tafsir commentary..." }
                        ayah.textEn.isNotBlank() -> ayah.textEn
                        else -> "Download offline Quran & Tafsirs to view full English commentary."
                    }
                }.ifBlank {
                    if (isArabic) "قم بتحميل التفسيرين للعمل بدون إنترنت لعرض التفسير الكامل." else "Download offline Quran to view full English commentary."
                }

                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                    shadowElevation = 14.dp,
                    border = BorderStroke(1.dp, Color(0xFFE2DDD2)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .testTag("docked_tafsir_sheet")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Top Row: Surah & Ayah Title + Muyassar/Tantawi Pill Switcher + Close X
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isArabic) {
                                    "سُورَةُ ${surah.nameAr} • الآية ${ArabicNormalizer.toArabicDigits(ayah.ayahNumber)}"
                                } else {
                                    "${surah.nameEn} • Ayah ${ayah.ayahNumber}"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                // Segmented Pill: Al-Muyassar vs Al-Wasit (Tantawi)
                                Surface(
                                    color = Color(0xFFF1F3F2),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0xFFDDE2DF))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        val isMuyassar = activeTafsir == TafsirType.MUYASSAR
                                        Surface(
                                            color = if (isMuyassar) EmeraldPrimary else Color.Transparent,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.clickable { activeTafsir = TafsirType.MUYASSAR }
                                        ) {
                                            Text(
                                                text = strings.tafsirMuyassar,
                                                color = if (isMuyassar) Color.White else Color(0xFF4B5563),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                        Surface(
                                            color = if (!isMuyassar) EmeraldPrimary else Color.Transparent,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.clickable { activeTafsir = TafsirType.TANTAWI }
                                        ) {
                                            Text(
                                                text = strings.tafsirTantawi,
                                                color = if (!isMuyassar) Color.White else Color(0xFF4B5563),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }

                                IconButton(
                                    onClick = { selectedAyah = null },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Close",
                                        tint = Color(0xFF6B7280),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        // English mode loading bar + compact Ayah reference
                        if (isGeneratingEnTafsir) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                LinearProgressIndicator(modifier = Modifier.weight(1f))
                                Text(
                                    text = "Translating Tafsir...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldPrimary
                                )
                            }
                        }

                        // Scrollable Tafsir Body
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 72.dp, max = 165.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (!isArabic && ayah.textEn.isNotBlank()) {
                                    Surface(
                                        color = MushafPaperCream,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, MushafBorderGold.copy(alpha = 0.5f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = ArabicNormalizer.formatForUthmanicHafsFont(ayah.textUthmani),
                                            fontFamily = UthmanicHafsFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 18.sp,
                                            lineHeight = 28.sp,
                                            color = EmeraldPrimary,
                                            textAlign = TextAlign.End,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = tafsirBody,
                                    fontSize = tafsirFontSize.sp,
                                    lineHeight = (tafsirFontSize * 1.55f).sp,
                                    color = Color(0xFF1F2937)
                                )
                            }
                        }

                        // Action Chips Row (matching Screenshot 3)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    if (isRecitationActive) viewModel.stopRecitation()
                                    else {
                                        ensureNotificationControlPermission()
                                        viewModel.playSingleAyah(ayah)
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .height(36.dp)
                                    .testTag("play_single_ayah_button")
                            ) {
                                Icon(
                                    if (isRecitationActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (isRecitationActive) strings.stopAudio else strings.listenAyah,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            TafsirActionChip(
                                label = if (isArabic) "تلاوة متصلة" else "Play Continuous",
                                icon = Icons.Rounded.PlaylistPlay,
                                onClick = {
                                    ensureNotificationControlPermission()
                                    viewModel.playAyahList(pageAyahs, startFromAyah = ayah)
                                }
                            )
                            TafsirActionChip(
                                label = if (isArabic) selectedReciter.nameAr else selectedReciter.nameEn,
                                icon = Icons.Rounded.Headphones,
                                onClick = { showRecitationsSheet = true }
                            )

                            val isSpeakingThisTafsir = isAudioPlaying &&
                                activeSpeechId == viewModel.tafsirSpeechId(ayah, activeTafsir)
                            TafsirActionChip(
                                label = if (isSpeakingThisTafsir) {
                                    if (isArabic) "إيقاف القراءة" else "Stop Tafsir"
                                } else {
                                    strings.listenTafsir
                                },
                                icon = if (isSpeakingThisTafsir) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                onClick = {
                                    viewModel.toggleTafsirSpeechForAyah(ayah, activeTafsir, isArabic = isArabic)
                                }
                            )
                            TafsirActionChip(
                                label = strings.saveReadingMark,
                                icon = Icons.Rounded.BookmarkBorder,
                                onClick = {
                                    viewModel.addBookmark(ayah, BookmarkType.READING)
                                    val sLabel = if (isArabic) surah.nameAr else surah.nameEn
                                    statusBanner = "${strings.saveReadingMark}: $sLabel (${ayah.ayahNumber})"
                                    selectedAyah = null
                                }
                            )
                            TafsirActionChip(
                                label = strings.saveMemorizeMark,
                                icon = Icons.Rounded.BookmarkAdd,
                                onClick = {
                                    viewModel.addBookmark(ayah, BookmarkType.MEMORIZATION)
                                    val sLabel = if (isArabic) surah.nameAr else surah.nameEn
                                    statusBanner = "${strings.saveMemorizeMark}: $sLabel (${ayah.ayahNumber})"
                                    selectedAyah = null
                                }
                            )
                            TafsirActionChip(
                                label = strings.askScholar,
                                icon = Icons.Rounded.ChatBubbleOutline,
                                onClick = {
                                    selectedAyah = null
                                    viewModel.askScholarAboutAyah(ayah)
                                }
                            )
                            TafsirActionChip(
                                label = strings.createVisualCard,
                                icon = Icons.Rounded.Image,
                                onClick = {
                                    selectedAyah = null
                                    viewModel.openAyahInStudio(ayah, activeTafsir)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Menu Sheet (Surah Index, Juz Index, Page Jump, Study Mode, Zoom, Offline Sync)
    if (showMenuSheet) {
        ModalBottomSheet(onDismissRequest = { showMenuSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isArabic) "خيارات المصحف الشريف" else "Mushaf Menu",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                HorizontalDivider()

                MushafMenuRow(
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    title = if (isStudyMode) strings.mushafModePage else strings.mushafModeStudy,
                    subtitle = if (isArabic) "التبديل بين صفحة المصحف المزخرفة ووضع الدراسة والتفسير" else "Switch between ornate Mushaf pages and Study mode",
                    onClick = {
                        showMenuSheet = false
                        val next = !isStudyMode
                        if (next) viewModel.selectStudySurah(QuranMetadata.surahForPage(currentPage).number)
                        viewModel.setMushafStudyMode(next)
                    }
                )
                MushafMenuRow(
                    icon = Icons.Rounded.Menu,
                    title = strings.surahIndex,
                    subtitle = if (isArabic) "114 سورة • انتقال سريع" else "All 114 Surahs",
                    onClick = {
                        showMenuSheet = false
                        showSurahIndex = true
                    }
                )
                MushafMenuRow(
                    icon = Icons.Rounded.BookmarkBorder,
                    title = strings.juzIndex,
                    subtitle = if (isArabic) "الأجزاء الثلاثون" else "30 Juz Index",
                    onClick = {
                        showMenuSheet = false
                        showJuzIndex = true
                    }
                )
                MushafMenuRow(
                    icon = Icons.Rounded.Search,
                    title = "${strings.goToPage} ($currentPage / 604)",
                    subtitle = if (isArabic) "الانتقال المباشر برقم الصفحة" else "Jump directly by page number",
                    onClick = {
                        showMenuSheet = false
                        showPageJumpDialog = true
                    }
                )
                MushafMenuRow(
                    icon = if (isPageZoomed) Icons.Rounded.ZoomOut else Icons.Rounded.ZoomIn,
                    title = if (isArabic) {
                        if (isPageZoomed) "إرجاع الإطار والحجم الأصلي" else "تكبير الصفحة على كامل الشاشة (بدون إطار)"
                    } else {
                        if (isPageZoomed) "Restore Frame & Normal Size" else "Full-Screen Word Zoom (No Frame)"
                    },
                    subtitle = if (isArabic) "انقر مرتين على صفحة المصحف لإزالة الإطار وتكبير الكلمات على كامل الشاشة" else "Double-tap on the Mushaf page to remove the frame and enlarge words to fit the screen",
                    onClick = {
                        showMenuSheet = false
                        isPageZoomed = !isPageZoomed
                    }
                )
                MushafMenuRow(
                    icon = Icons.Rounded.Headphones,
                    title = if (isArabic) "القرّاء وتحميل التلاوات بدون نت" else "Reciters & Offline Audio",
                    subtitle = if (isArabic) {
                        val saved = reciterStatsMap[selectedReciter]?.downloadedAyahCount ?: 0
                        "${selectedReciter.nameAr} • $saved آية محفوظة بدون نت"
                    } else {
                        val saved = reciterStatsMap[selectedReciter]?.downloadedAyahCount ?: 0
                        "${selectedReciter.nameEn} • $saved ayahs offline"
                    },
                    onClick = {
                        showMenuSheet = false
                        showRecitationsSheet = true
                    }
                )
                MushafMenuRow(
                    icon = if (isRecitationActive) Icons.Rounded.Stop else Icons.Rounded.PlaylistPlay,
                    title = if (isArabic) {
                        if (isRecitationActive) "إيقاف التلاوة" else "تشغيل التلاوة متصلة (تلقائياً)"
                    } else {
                        if (isRecitationActive) "Stop Recitation" else "Play Continuous Recitation"
                    },
                    subtitle = if (isArabic) "بصوت ${selectedReciter.nameAr}" else selectedReciter.nameEn,
                    onClick = {
                        showMenuSheet = false
                        if (isRecitationActive) viewModel.stopRecitation()
                        else {
                            ensureNotificationControlPermission()
                            viewModel.playAyahList(pageAyahs)
                        }
                    }
                )
                MushafMenuRow(
                    icon = if (cachedPageCount >= 604) Icons.Rounded.CloudDone else Icons.Rounded.CloudDownload,
                    title = strings.offlineDownloadTitle,
                    subtitle = "$cachedPageCount / 604 ${strings.pageLabel}",
                    onClick = {
                        showMenuSheet = false
                        showOfflineDialog = true
                    }
                )
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    // Bookmarks & Offline Sync Sheet
    if (showBookmarksSheet) {
        ModalBottomSheet(onDismissRequest = { showBookmarksSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.bookmarksTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = {
                        showBookmarksSheet = false
                        showOfflineDialog = true
                    }) {
                        Icon(
                            if (cachedPageCount >= 604) Icons.Rounded.CloudDone else Icons.Rounded.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("$cachedPageCount/604")
                    }
                }
                if (bookmarks.isEmpty()) {
                    Text(
                        text = strings.noBookmarksYet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(bookmarks, key = { it.id }) { bm ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        showBookmarksSheet = false
                                        viewModel.openPageInMushaf(bm.pageNumber)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${if (isArabic) bm.surahNameAr else bm.surahNameEn} • ${strings.ayahLabel} ${bm.ayahNumber} (${strings.pageLabel} ${bm.pageNumber})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = bm.previewText,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1
                                        )
                                    }
                                    IconButton(onClick = { viewModel.deleteBookmark(bm.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Surah Index Sheet
    if (showSurahIndex) {
        var surahFilter by rememberSaveable { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { showSurahIndex = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(strings.surahIndex, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = surahFilter,
                    onValueChange = { surahFilter = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(strings.searchVerses) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true
                )
                val list = remember(surahFilter) {
                    val q = ArabicNormalizer.stripDiacritics(surahFilter).lowercase()
                    if (q.isEmpty()) QuranMetadata.surahs
                    else QuranMetadata.surahs.filter {
                        ArabicNormalizer.stripDiacritics(it.nameAr).contains(q) ||
                            it.nameEn.lowercase().contains(q) ||
                            it.number.toString() == q
                    }
                }
                LazyColumn(modifier = Modifier.height(380.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(list, key = { it.number }) { s ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showSurahIndex = false
                                    if (isStudyMode) {
                                        viewModel.selectStudySurah(s.number)
                                    } else {
                                        viewModel.openPageInMushaf(s.startPage)
                                    }
                                },
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("${s.number}", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = if (isArabic) s.nameAr else "${s.nameEn} (${s.nameAr})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (isArabic) "${s.ayahCount} آية • ص ${s.startPage}" else "${s.ayahCount} ayahs • p.${s.startPage}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = if (s.isMakki) (if (isArabic) "مكية" else "Makki") else (if (isArabic) "مدنية" else "Madani"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Juz Index Sheet
    if (showJuzIndex) {
        ModalBottomSheet(onDismissRequest = { showJuzIndex = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(strings.juzIndex, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                LazyColumn(modifier = Modifier.height(380.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(QuranMetadata.juzList, key = { it.number }) { juz ->
                        val startSurah = QuranMetadata.surahByNumber(juz.startSurah)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showJuzIndex = false
                                    viewModel.setMushafStudyMode(false)
                                    viewModel.openPageInMushaf(juz.startPage)
                                },
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = if (isArabic) juz.nameAr else juz.nameEn,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (isArabic) "يبدأ من سورة ${startSurah.nameAr} (${juz.startAyah})" else "Starts at ${startSurah.nameEn} (${juz.startAyah})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text("${strings.pageLabel} ${juz.startPage}", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    // Search Verses Sheet
    if (showSearchDialog) {
        var searchQuery by rememberSaveable { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { showSearchDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(strings.searchVerses, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        viewModel.searchVerses(it)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(strings.searchVerses) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true
                )
                LazyColumn(modifier = Modifier.height(340.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(searchResults, key = { "${it.surahNumber}:${it.ayahNumber}" }) { item ->
                        val s = QuranMetadata.surahByNumber(item.surahNumber)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showSearchDialog = false
                                    viewModel.openPageInMushaf(item.pageNumber)
                                    selectedAyah = item
                                },
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "${if (isArabic) s.nameAr else s.nameEn} • ${strings.ayahLabel} ${item.ayahNumber} (${strings.pageLabel} ${item.pageNumber})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isArabic || item.textEn.isBlank()) ArabicNormalizer.formatForUthmanicHafsFont(item.textUthmani) else item.textEn,
                                    fontFamily = if (isArabic || item.textEn.isBlank()) UthmanicHafsFontFamily else FontFamily.Serif,
                                    fontWeight = if (isArabic || item.textEn.isBlank()) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = if (isArabic || item.textEn.isBlank()) 20.sp else 15.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Page Jump Dialog
    if (showPageJumpDialog) {
        var pageInput by rememberSaveable { mutableStateOf(currentPage.toString()) }
        AlertDialog(
            onDismissRequest = { showPageJumpDialog = false },
            title = { Text("${strings.goToPage} (1 - 604)") },
            text = {
                OutlinedTextField(
                    value = pageInput,
                    onValueChange = { if (it.all(Char::isDigit) && it.length <= 3) pageInput = it },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val p = pageInput.toIntOrNull()?.coerceIn(1, 604) ?: 1
                    showPageJumpDialog = false
                    viewModel.setMushafStudyMode(false)
                    viewModel.openPageInMushaf(p)
                }) {
                    Text(strings.goToPage)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPageJumpDialog = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel")
                }
            }
        )
    }

    // Offline 604-Page + 2 Tafsirs Download Dialog
    if (showOfflineDialog) {
        AlertDialog(
            onDismissRequest = { showOfflineDialog = false },
            title = { Text(strings.offlineDownloadTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isArabic) {
                            "الصفحات المحفوظة محلياً: $cachedPageCount / 604"
                        } else {
                            "Locally cached pages: $cachedPageCount / 604"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    when (val st = downloadState) {
                        is OfflineDownloadState.Downloading -> {
                            Text(if (isArabic) st.stageLabelAr else st.stageLabelEn)
                            LinearProgressIndicator(
                                progress = { st.progressPercent / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("${st.progressPercent}%", style = MaterialTheme.typography.labelMedium)
                        }
                        is OfflineDownloadState.Completed -> {
                            Text(
                                text = strings.offlineReady,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        is OfflineDownloadState.Error -> {
                            Text(st.message, color = MaterialTheme.colorScheme.error)
                        }
                        OfflineDownloadState.Idle -> {
                            Text(
                                if (isArabic) {
                                    "سيتم تحميل المصحف الشريف كاملاً (604 صفحة) مع التفسير الميسر والتفسير الوسيط لطنطاوي وحفظها في قاعدة بيانات الهاتف للعمل دون إنترنت."
                                } else {
                                    "Downloads all 604 Mushaf pages with Al-Muyassar and Al-Wasit (Tantawi) tafsirs into local Room storage for full offline use."
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (downloadState !is OfflineDownloadState.Downloading) {
                    Button(onClick = { viewModel.startFullOfflineDownload() }) {
                        Text(strings.downloadFullQuran)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    if (downloadState is OfflineDownloadState.Completed || downloadState is OfflineDownloadState.Error) {
                        viewModel.resetOfflineDownloadState()
                    }
                    showOfflineDialog = false
                }) {
                    Text(if (isArabic) "إغلاق" else "Close")
                }
            }
        )
    }

    // Reciters & Offline Audio Downloads Bottom Sheet
    if (showRecitationsSheet) {
        val currentSurahMeta = QuranMetadata.surahForPage(currentPage)
        RecitationsBottomSheet(
            selectedReciter = selectedReciter,
            reciterStatsMap = reciterStatsMap,
            downloadState = recitationDownloadState,
            currentPageNumber = currentPage,
            currentSurahNumber = if (isStudyMode) studySurah else currentSurahMeta.number,
            hasCurrentPageAyahs = pageAyahs.isNotEmpty(),
            isArabic = isArabic,
            onSelectReciter = { viewModel.setSelectedReciter(it) },
            onDownloadCurrentPage = {
                viewModel.downloadPageRecitation(currentPage, pageAyahs, selectedReciter)
            },
            onDownloadSurah = { surahNum ->
                viewModel.downloadSurahRecitation(surahNum, selectedReciter)
            },
            onDownloadFullQuran = {
                viewModel.downloadFullQuranRecitation(selectedReciter)
            },
            onCancelDownload = { viewModel.cancelRecitationDownload() },
            onDeleteReciterDownloads = { rec -> viewModel.deleteReciterDownloads(rec) },
            onDeleteSurahDownloads = { rec, surahNum -> viewModel.deleteSurahDownloads(rec, surahNum) },
            onDismiss = {
                viewModel.resetRecitationDownloadState()
                showRecitationsSheet = false
            }
        )
    }
}

@Composable
private fun TafsirActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0xFFD5DAD7)),
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = Color(0xFF374151), modifier = Modifier.size(15.dp))
            Text(
                text = label,
                color = Color(0xFF1F2937),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun MushafMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MushafOrnateBookPage(
    pageNumber: Int,
    ayahs: List<AyahEntity>,
    selectedAyah: AyahEntity?,
    currentlyPlayingAyah: Pair<Int, Int>?,
    selectedReciter: QuranReciter,
    isAudioPlaying: Boolean,
    isBookmarked: Boolean,
    isZoomed: Boolean,
    isArabic: Boolean,
    strings: UiStrings,
    textMeasurer: TextMeasurer,
    solvedLayoutCache: MutableMap<String, SolvedMushafLayout>,
    onToggleZoom: () -> Unit,
    onAyahTap: (AyahEntity) -> Unit,
    onHomeClick: () -> Unit,
    onLanguageToggle: () -> Unit,
    onSearchClick: () -> Unit,
    onBookmarksClick: () -> Unit,
    onPlayPageToggle: () -> Unit,
    onRecitersClick: () -> Unit,
    onMenuClick: () -> Unit,
    onPageNumberClick: () -> Unit,
    onDownloadPrompt: () -> Unit
) {
    val surahMeta = QuranMetadata.surahForPage(pageNumber)
    val juzMeta = QuranMetadata.juzForPage(pageNumber)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MushafPaperCream)
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { onToggleZoom() })
            }
    ) {
        val density = LocalDensity.current

        val fullWidthDp = maxWidth
        val fullHeightDp = maxHeight
        val isCompactPhone = fullWidthDp < 480.dp
        val isMobilePhone = minOf(fullWidthDp, fullHeightDp) < 600.dp
        val isLandscape = fullWidthDp > fullHeightDp
        val innerPadHorizontalDp = if (isZoomed) 2.dp else if (isCompactPhone) 4.dp else 12.dp
        val innerPadTopDp = if (isZoomed) 6.dp else if (isCompactPhone) 42.dp else 44.dp
        val innerPadBottomDp = if (isZoomed) 6.dp else if (isCompactPhone) 34.dp else 36.dp

        val availWidthDp = (fullWidthDp - innerPadHorizontalDp * 2).coerceAtLeast(120.dp)
        val availHeightDp = (fullHeightDp - innerPadTopDp - innerPadBottomDp).coerceAtLeast(120.dp)
        // Fill full available screen width in both portrait and landscape on both mobile and tablet
        val innerWidthDp = availWidthDp
        val innerHeightDp = availHeightDp

        val scaleRatio = minOf(
            innerWidthDp.value / 360f,
            innerHeightDp.value / 680f
        ).coerceIn(1.0f, 2.2f)
        val sectionSpacingDp = (5f * scaleRatio).coerceIn(5f, 11.dp.value).dp

        // 1. Clean Classic Madani Mushaf Double-Hairline Border + Crimson Ribbon Marker
        if (!isZoomed) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val frameColor = Color(0xFF9E6E46).copy(alpha = 0.65f)
                val goldAccent = Color(0xFFC49A45).copy(alpha = 0.55f)
                val outerInset = if (isCompactPhone) 1.5.dp.toPx() else 3.dp.toPx()
                val innerInset = if (isCompactPhone) 3.5.dp.toPx() else 6.5.dp.toPx()

                drawRect(color = MushafPaperCream, topLeft = Offset.Zero, size = size)
                drawRect(
                    color = frameColor,
                    topLeft = Offset(outerInset, outerInset),
                    size = Size(size.width - outerInset * 2, size.height - outerInset * 2),
                    style = Stroke(width = 1.1.dp.toPx())
                )
                drawRect(
                    color = goldAccent,
                    topLeft = Offset(innerInset, innerInset),
                    size = Size(size.width - innerInset * 2, size.height - innerInset * 2),
                    style = Stroke(width = 0.75.dp.toPx())
                )

                // Top-right crimson bookmark ribbon accent tucked in corner
                val ribbonW = 10.dp.toPx()
                val ribbonH = if (isBookmarked) 38.dp.toPx() else 26.dp.toPx()
                val rx = size.width - outerInset - ribbonW - 3.dp.toPx()
                val ry = outerInset
                val ribbonPath = Path().apply {
                    moveTo(rx, ry)
                    lineTo(rx + ribbonW, ry)
                    lineTo(rx + ribbonW, ry + ribbonH)
                    lineTo(rx + ribbonW / 2f, ry + ribbonH - 6.dp.toPx())
                    lineTo(rx, ry + ribbonH)
                    close()
                }
                drawPath(
                    path = ribbonPath,
                    color = if (isBookmarked) Color(0xFFD14B5A) else Color(0xFFE06D78).copy(alpha = 0.85f)
                )
            }
        }

        // 2. Fixed-Layout Inner Mushaf Page Box (15-Line Madani Layout, Large & Bold Uthmani Script on Mobile)
        val fontScale = density.fontScale.coerceIn(0.75f, 1.5f)
        val grouped = remember(ayahs) { ayahs.groupBy { it.surahNumber } }
        val innerWidthIntPx = with(density) { innerWidthDp.roundToPx().coerceAtLeast(100) }
        val innerHeightIntPx = with(density) { innerHeightDp.roundToPx().coerceAtLeast(100) }
        val pageFontFamily = if (isArabic) UthmanicHafsFontFamily else FontFamily.Serif
        val pageFontWeight = if (isArabic) {
            if (isMobilePhone) FontWeight.ExtraBold else FontWeight.Normal
        } else {
            FontWeight.Normal
        }
        val pageInkColor = if (isArabic) {
            if (isMobilePhone) Color.Black else Color(0xFF0C0C0A)
        } else {
            MushafInkDark
        }
        // Gentle horizontal condensation on compact portrait phones lets 15-line calligraphy grow larger in both normal and zoomed modes
        val pageGeometricTransform = remember(isArabic, innerWidthDp) {
            if (isArabic && innerWidthDp < 460.dp) TextGeometricTransform(scaleX = 0.81f) else null
        }

        val surahMeasureBlocks = remember(grouped, isArabic) {
            grouped.map { (sNum, list) ->
                val hasHeader = list.firstOrNull()?.ayahNumber == 1
                val hasBismillah = hasHeader && sNum != 1 && sNum != 9
                val measuredText = buildAnnotatedString {
                    list.forEach { ayah ->
                        if (isArabic) {
                            append(ArabicNormalizer.formatForUthmanicHafsFont(ayah.textUthmani))
                            append("\u00A0")
                            append(ArabicNormalizer.toArabicDigits(ayah.ayahNumber))
                            append(" ")
                        } else {
                            append(ayah.textEn.ifBlank { ayah.textUthmani })
                            append(" ")
                            withStyle(
                                SpanStyle(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 0.84.em
                                )
                            ) {
                                append("(${ayah.ayahNumber})")
                            }
                            append(" ")
                        }
                    }
                }
                Triple(hasHeader, hasBismillah, measuredText)
            }
        }

        val layoutCacheKey = "$pageNumber:$isArabic:$isLandscape:$isMobilePhone:$innerWidthIntPx:$innerHeightIntPx:${(fontScale * 100).toInt()}:${ayahs.size}"

        // Exact 15-line Madani Mushaf solver for Arabic pages (cached & optimized for smooth swiping)
        val solvedLayout = remember(surahMeasureBlocks, layoutCacheKey) {
            if (ayahs.isEmpty()) {
                return@remember SolvedMushafLayout(20f, 32f, innerWidthIntPx)
            }
            solvedLayoutCache[layoutCacheKey]?.let { return@remember it }

            val spacingPx = with(density) { sectionSpacingDp.roundToPx() }
            val bannerOnlyPx = with(density) { (48f * scaleRatio.coerceIn(1f, 1.65f)).dp.roundToPx() }
            val bannerWithBismillahPx = with(density) { (86f * scaleRatio.coerceIn(1f, 1.65f)).dp.roundToPx() }
            val fixedOverheadPx = with(density) { 4.dp.roundToPx() } + surahMeasureBlocks.sumOf { (hasHeader, hasBismillah, _) ->
                val bannerH = when {
                    hasBismillah -> bannerWithBismillahPx + spacingPx
                    hasHeader -> bannerOnlyPx + spacingPx
                    else -> 0
                }
                bannerH + spacingPx
            }
            val targetTextHeightPx = ((innerHeightIntPx - fixedOverheadPx) * 0.99f).toInt().coerceAtLeast(120)
            val totalChars = surahMeasureBlocks.sumOf { it.third.length }
            val isShortDecorativePage = pageNumber == 1 || pageNumber == 2 ||
                (totalChars < 320 && surahMeasureBlocks.size == 1)

            fun measureBlocks(sp: Float, widthPx: Int, ratio: Float): Pair<Int, Int> {
                val style = TextStyle(
                    fontFamily = pageFontFamily,
                    fontWeight = pageFontWeight,
                    fontSize = sp.sp,
                    lineHeight = (sp * ratio).sp,
                    textAlign = if (isArabic) TextAlign.Justify else TextAlign.Start,
                    textGeometricTransform = pageGeometricTransform,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    lineHeightStyle = LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Center,
                        trim = LineHeightStyle.Trim.None
                    )
                )
                var totalLines = 0
                var totalH = 0
                for ((_, _, text) in surahMeasureBlocks) {
                    val res = textMeasurer.measure(
                        text = text,
                        style = style,
                        constraints = Constraints(maxWidth = widthPx)
                    )
                    totalLines += res.lineCount
                    totalH += res.size.height
                }
                return totalLines to totalH
            }

            val resolved = if (isArabic && !isShortDecorativePage) {
                val bannerLineSlots = surahMeasureBlocks.sumOf { (hasHeader, hasBismillah, _) ->
                    when {
                        hasBismillah -> 2
                        hasHeader -> 1
                        else -> 0
                    }
                }
                val targetBodyLines = (15 - bannerLineSlots).coerceAtLeast(4)
                val minLineRatio = if (isLandscape) 1.20f else 1.26f
                val lowSp = 13.5f
                val highSp = (42.0f / fontScale).coerceIn(26.0f, 46.0f)

                var lo = lowSp
                var hi = highSp
                var bestSpForBase = lowSp
                repeat(12) {
                    val mid = (lo + hi) / 2f
                    val (lines, h) = measureBlocks(mid, innerWidthIntPx, minLineRatio)
                    if (lines <= targetBodyLines && h <= targetTextHeightPx) {
                        bestSpForBase = mid
                        lo = mid
                    } else {
                        hi = mid
                    }
                }
                val (linesBase, hBase) = measureBlocks(bestSpForBase, innerWidthIntPx, minLineRatio)
                var chosenSp = bestSpForBase
                var chosenWidth = innerWidthIntPx
                var chosenLines = linesBase
                var foundExact = (linesBase == targetBodyLines && hBase <= targetTextHeightPx)

                // Probe slightly narrower widths only when they can yield a larger font size at 15 lines
                for (widthFactor in listOf(0.985f, 0.97f, 0.96f)) {
                    val candWidth = (innerWidthIntPx * widthFactor).toInt().coerceAtLeast(120)
                    val probeSp = if (foundExact) (chosenSp + 0.05f).coerceAtMost(highSp) else lowSp
                    val (probeLines, probeH) = measureBlocks(probeSp, candWidth, minLineRatio)
                    if (probeLines > targetBodyLines || probeH > targetTextHeightPx) continue

                    var wLo = probeSp
                    var wHi = if (foundExact) (chosenSp + 2.5f).coerceAtMost(highSp) else highSp
                    var bestSpForW = probeSp
                    repeat(8) {
                        val mid = (wLo + wHi) / 2f
                        val (lines, h) = measureBlocks(mid, candWidth, minLineRatio)
                        if (lines <= targetBodyLines && h <= targetTextHeightPx) {
                            bestSpForW = mid
                            wLo = mid
                        } else {
                            wHi = mid
                        }
                    }
                    val (linesAtBest, hAtBest) = measureBlocks(bestSpForW, candWidth, minLineRatio)
                    if (linesAtBest == targetBodyLines && hAtBest <= targetTextHeightPx && (!foundExact || bestSpForW > chosenSp)) {
                        chosenSp = bestSpForW
                        chosenWidth = candWidth
                        chosenLines = linesAtBest
                        foundExact = true
                    }
                }

                if (!foundExact && chosenLines < targetBodyLines) {
                    val maxRatio = 2.25f
                    var rLo = minLineRatio
                    var rHi = maxRatio
                    var rBest = minLineRatio
                    repeat(8) {
                        val rMid = (rLo + rHi) / 2f
                        if (measureBlocks(chosenSp, chosenWidth, rMid).second <= targetTextHeightPx) {
                            rBest = rMid
                            rLo = rMid
                        } else {
                            rHi = rMid
                        }
                    }
                    SolvedMushafLayout(chosenSp, chosenSp * rBest, chosenWidth)
                } else {
                    val slotPx = targetTextHeightPx.toFloat() / chosenLines.coerceAtLeast(1)
                    val slotSp = with(density) { slotPx.toSp().value }
                    val finalRatio = (slotSp / chosenSp).coerceIn(minLineRatio, 2.35f)
                    var finalLineHeightSp = chosenSp * finalRatio
                    if (measureBlocks(chosenSp, chosenWidth, finalRatio).second > targetTextHeightPx) {
                        var rLo = minLineRatio
                        var rHi = finalRatio
                        var rBest = minLineRatio
                        repeat(8) {
                            val rMid = (rLo + rHi) / 2f
                            if (measureBlocks(chosenSp, chosenWidth, rMid).second <= targetTextHeightPx) {
                                rBest = rMid
                                rLo = rMid
                            } else {
                                rHi = rMid
                            }
                        }
                        finalLineHeightSp = chosenSp * rBest
                    }
                    SolvedMushafLayout(chosenSp, finalLineHeightSp, chosenWidth)
                }
            } else {
                val low = if (isArabic) 15.0f else 11.5f
                val highLimit = if (isArabic) {
                    ((29.5f * scaleRatio) / fontScale).coerceIn(25.0f, 38.0f)
                } else {
                    if (isShortDecorativePage) {
                        ((22.0f * scaleRatio) / fontScale).coerceIn(18.0f, 28.0f)
                    } else {
                        (34.0f / fontScale).coerceIn(26.0f, 44.0f)
                    }
                }
                val baseRatio = if (isArabic) 1.52f else 1.44f
                var searchLow = low
                var searchHigh = highLimit
                var best = searchLow
                repeat(12) {
                    val mid = (searchLow + searchHigh) / 2f
                    if (measureBlocks(mid, innerWidthIntPx, baseRatio).second <= targetTextHeightPx) {
                        best = mid
                        searchLow = mid
                    } else {
                        searchHigh = mid
                    }
                }
                val resolvedFont = best.coerceIn(low, highLimit)
                val maxRatio = if (isArabic) 1.92f else 1.95f
                val baseHeightPx = measureBlocks(resolvedFont, innerWidthIntPx, baseRatio).second
                val resolvedLineRatio = if (baseHeightPx in 1 until targetTextHeightPx) {
                    var rLow = baseRatio
                    var rHigh = maxRatio
                    var rBest = baseRatio
                    repeat(10) {
                        val rMid = (rLow + rHigh) / 2f
                        if (measureBlocks(resolvedFont, innerWidthIntPx, rMid).second <= targetTextHeightPx) {
                            rBest = rMid
                            rLow = rMid
                        } else {
                            rHigh = rMid
                        }
                    }
                    rBest
                } else {
                    baseRatio
                }
                SolvedMushafLayout(resolvedFont, resolvedFont * resolvedLineRatio, innerWidthIntPx)
            }
            solvedLayoutCache[layoutCacheKey] = resolved
            resolved
        }

        val resolvedBoxWidthDp = with(density) { solvedLayout.textWidthPx.toDp() }
        val pageFontSp = solvedLayout.fontSizeSp
        val lineHeightSp = solvedLayout.lineHeightSp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadTopDp, bottom = innerPadBottomDp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .requiredWidth(resolvedBoxWidthDp)
                    .heightIn(max = innerHeightDp),
                contentAlignment = Alignment.Center
            ) {
            if (ayahs.isEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = if (isArabic) "صفحة $pageNumber • سورة ${surahMeta.nameAr}" else "Page $pageNumber • ${surahMeta.nameEn}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary
                    )
                    Text(
                        text = if (isArabic) {
                            "هذه الصفحة غير محملة محلياً بعد. يمكنك تحميل المصحف كاملاً للعمل بدون إنترنت."
                        } else {
                            "This page is not cached locally yet. Download the full Quran for offline reading."
                        },
                        textAlign = TextAlign.Center,
                        color = MushafInkDark.copy(alpha = 0.75f)
                    )
                    Button(
                        onClick = onDownloadPrompt,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.downloadFullQuran, color = Color.White)
                    }
                }
            } else {
                val bannerTitleSp = if (isArabic) {
                    (pageFontSp * 0.88f).coerceIn(17f, 34f).sp
                } else {
                    (pageFontSp * 1.05f).coerceIn(16f, 26f).sp
                }
                val bannerBismillahSp = if (isArabic) {
                    (pageFontSp * 0.88f).coerceIn(16f, 30f).sp
                } else {
                    (pageFontSp * 0.86f).coerceIn(13f, 20f).sp
                }
                val pageDir = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

                CompositionLocalProvider(LocalLayoutDirection provides pageDir) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(sectionSpacingDp)
                        ) {
                            grouped.forEach { (sNum, list) ->
                                val sInfo = QuranMetadata.surahByNumber(sNum)
                                if (list.firstOrNull()?.ayahNumber == 1) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = Color(0xFFF3E8D2),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.2.dp, MushafBorderGold)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 5.dp, horizontal = 12.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = if (isArabic) "سُورَةُ ${sInfo.nameAr}" else "Surah ${sInfo.nameEn}",
                                                fontFamily = if (isArabic) AmiriFontFamily else FontFamily.Serif,
                                                fontSize = bannerTitleSp,
                                                fontWeight = FontWeight.Bold,
                                                color = EmeraldPrimary,
                                                textAlign = TextAlign.Center
                                            )
                                            if (sNum != 1 && sNum != 9) {
                                                val bismillahText = if (isArabic) {
                                                    ArabicNormalizer.formatForUthmanicHafsFont("بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ")
                                                } else {
                                                    "In the name of Allah, the Entirely Merciful, the Especially Merciful"
                                                }
                                                val bismillahStyle = TextStyle(
                                                    fontFamily = pageFontFamily,
                                                    fontWeight = pageFontWeight,
                                                    fontStyle = if (isArabic) FontStyle.Normal else FontStyle.Italic,
                                                    fontSize = bannerBismillahSp,
                                                    color = pageInkColor,
                                                    textAlign = TextAlign.Center
                                                )
                                                Box(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (isArabic && isMobilePhone) {
                                                        Text(
                                                            text = bismillahText,
                                                            style = bismillahStyle.copy(color = Color.Black.copy(alpha = 0.65f)),
                                                            modifier = Modifier.offset(x = 0.55.dp)
                                                        )
                                                    }
                                                    Text(
                                                        text = bismillahText,
                                                        style = bismillahStyle
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                val ayahMap = remember(list) {
                                    list.associateBy { "${it.surahNumber}:${it.ayahNumber}" }
                                }
                                val annotatedPage: AnnotatedString = remember(list, selectedAyah, currentlyPlayingAyah, isArabic, pageInkColor) {
                                    buildAnnotatedString {
                                        list.forEach { ayah ->
                                            val key = "${ayah.surahNumber}:${ayah.ayahNumber}"
                                            val isSelected = selectedAyah?.surahNumber == ayah.surahNumber &&
                                                selectedAyah.ayahNumber == ayah.ayahNumber
                                            val isRecitingNow = currentlyPlayingAyah?.first == ayah.surahNumber &&
                                                currentlyPlayingAyah.second == ayah.ayahNumber
                                            val highlightBg = when {
                                                isRecitingNow -> Color(0xFFD1FAE5).copy(alpha = 0.72f)
                                                isSelected -> MushafHighlightWarm.copy(alpha = 0.72f)
                                                else -> Color.Transparent
                                            }
                                            val verseBody = if (isArabic) {
                                                ArabicNormalizer.formatForUthmanicHafsFont(ayah.textUthmani)
                                            } else {
                                                ayah.textEn.ifBlank { ayah.textUthmani }
                                            }
                                            val marker = if (isArabic) {
                                                ArabicNormalizer.toArabicDigits(ayah.ayahNumber)
                                            } else {
                                                "(${ayah.ayahNumber})"
                                            }

                                            pushStringAnnotation(tag = "AYAH", annotation = key)
                                            withStyle(
                                                SpanStyle(
                                                    background = highlightBg,
                                                    color = pageInkColor
                                                )
                                            ) {
                                                append(verseBody)
                                                append(if (isArabic) "\u00A0" else " ")
                                            }
                                            if (isArabic) {
                                                withStyle(
                                                    SpanStyle(
                                                        background = highlightBg,
                                                        color = if (isSelected || isRecitingNow) EmeraldPrimary else Color(0xFF3E2E1E)
                                                    )
                                                ) {
                                                    append(marker)
                                                }
                                            } else {
                                                withStyle(
                                                    SpanStyle(
                                                        background = highlightBg,
                                                        color = if (isSelected || isRecitingNow) EmeraldPrimary else Color(0xFF9C7232),
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 0.84.em
                                                    )
                                                ) {
                                                    append(marker)
                                                }
                                            }
                                            pop()
                                            append(" ")
                                        }
                                    }
                                }

                                var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
                                val pageTextStyle = TextStyle(
                                    fontFamily = pageFontFamily,
                                    fontWeight = pageFontWeight,
                                    fontSize = pageFontSp.sp,
                                    lineHeight = lineHeightSp.sp,
                                    textAlign = if (isArabic) TextAlign.Justify else TextAlign.Start,
                                    textGeometricTransform = pageGeometricTransform,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    lineHeightStyle = LineHeightStyle(
                                        alignment = LineHeightStyle.Alignment.Center,
                                        trim = LineHeightStyle.Trim.None
                                    )
                                )

                                Box(modifier = Modifier.fillMaxWidth()) {
                                    if (isArabic && isMobilePhone) {
                                        Text(
                                            text = annotatedPage.text,
                                            style = pageTextStyle.copy(color = Color.Black.copy(alpha = 0.65f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .offset(x = 0.55.dp)
                                        )
                                    }
                                    Text(
                                        text = annotatedPage,
                                        style = pageTextStyle,
                                        onTextLayout = { textLayoutResult = it },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .pointerInput(annotatedPage, ayahMap) {
                                                detectTapGestures(
                                                    onDoubleTap = { onToggleZoom() },
                                                    onTap = { tapOffset ->
                                                        val layout = textLayoutResult ?: return@detectTapGestures
                                                        val charIdx = layout.getOffsetForPosition(tapOffset)
                                                        val ann = annotatedPage
                                                            .getStringAnnotations("AYAH", charIdx, charIdx)
                                                            .firstOrNull()
                                                        if (ann != null) {
                                                            ayahMap[ann.item]?.let { onAyahTap(it) }
                                                        }
                                                    }
                                                )
                                            }
                                            .testTag("mushaf_page_text_$pageNumber")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        // 3. Top Corner Pills + Floating White Toolbar (strictly single-line at top edge, never overlaps text)
        if (!isZoomed) {
            val pillTextStyle = TextStyle(
                fontSize = if (isCompactPhone) 11.sp else 12.sp,
                fontWeight = FontWeight.Bold,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = if (isCompactPhone) 6.dp else 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(if (isCompactPhone) 4.dp else 8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFFB58C5A)),
                    shadowElevation = 2.dp,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = if (isArabic) juzMeta.nameAr else juzMeta.nameEn,
                        style = pillTextStyle,
                        color = MushafInkDark,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(
                            horizontal = if (isCompactPhone) 7.dp else 10.dp,
                            vertical = if (isCompactPhone) 5.dp else 6.dp
                        )
                    )
                }

                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFCBC4B7)),
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = if (isCompactPhone) 4.dp else 6.dp,
                            vertical = 3.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isCompactPhone) 1.dp else 2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onHomeClick)
                                .padding(horizontal = if (isCompactPhone) 6.dp else 8.dp, vertical = 4.dp)
                                .testTag("mushaf_home_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Home,
                                contentDescription = strings.homeLabel,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            if (!isCompactPhone) {
                                Text(
                                    text = strings.homeLabel,
                                    style = pillTextStyle,
                                    color = EmeraldPrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onLanguageToggle)
                                .padding(horizontal = if (isCompactPhone) 5.dp else 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (isArabic) "EN" else "ع",
                                style = pillTextStyle,
                                color = Color(0xFF374151),
                                maxLines = 1,
                                softWrap = false
                            )
                            Icon(
                                Icons.Rounded.Translate,
                                contentDescription = "Language",
                                tint = Color(0xFF374151),
                                modifier = Modifier.size(14.dp)
                            )
                        }

                        IconButton(
                            onClick = onSearchClick,
                            modifier = Modifier.size(if (isCompactPhone) 28.dp else 30.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = strings.searchVerses,
                                tint = Color(0xFF374151),
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        IconButton(
                            onClick = onBookmarksClick,
                            modifier = Modifier.size(if (isCompactPhone) 28.dp else 30.dp)
                        ) {
                            Icon(
                                Icons.Rounded.BookmarkBorder,
                                contentDescription = strings.bookmarksTitle,
                                tint = Color(0xFF374151),
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        IconButton(
                            onClick = onMenuClick,
                            modifier = Modifier
                                .size(if (isCompactPhone) 28.dp else 30.dp)
                                .testTag("mushaf_menu_button")
                        ) {
                            Icon(
                                Icons.Rounded.Menu,
                                contentDescription = "Menu",
                                tint = Color(0xFF374151),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFFB58C5A)),
                    shadowElevation = 2.dp,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = if (isArabic) "سورة ${surahMeta.nameAr}" else surahMeta.nameEn,
                        style = pillTextStyle,
                        color = MushafInkDark,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(
                            horizontal = if (isCompactPhone) 7.dp else 10.dp,
                            vertical = if (isCompactPhone) 5.dp else 6.dp
                        )
                    )
                }
            }

            // 4. Bottom Row: Play Page + Centered Page Number Tab + Reciter & Offline Selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Surface(
                    color = if (isAudioPlaying) MaterialTheme.colorScheme.errorContainer else Color.White,
                    shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isAudioPlaying) MaterialTheme.colorScheme.error else Color(0xFFB58C5A)
                    ),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .clickable(enabled = ayahs.isNotEmpty(), onClick = onPlayPageToggle)
                        .testTag("mushaf_play_page_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            if (isAudioPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = if (isArabic) "تشغيل تلاوة الصفحة" else "Play Page Recitation",
                            tint = if (isAudioPlaying) MaterialTheme.colorScheme.error else EmeraldPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isArabic) {
                                if (isAudioPlaying) "إيقاف" else "تلاوة"
                            } else {
                                if (isAudioPlaying) "Stop" else "Listen"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isAudioPlaying) MaterialTheme.colorScheme.error else EmeraldPrimary
                        )
                    }
                }

                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                    border = BorderStroke(1.dp, Color(0xFFB58C5A)),
                    shadowElevation = 2.dp,
                    modifier = Modifier.clickable(onClick = onPageNumberClick)
                ) {
                    Text(
                        text = if (isArabic) ArabicNormalizer.toArabicDigits(pageNumber) else "$pageNumber",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MushafInkDark,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 5.dp)
                    )
                }

                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                    border = BorderStroke(1.dp, Color(0xFFB58C5A)),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .clickable(onClick = onRecitersClick)
                        .testTag("mushaf_reciters_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Headphones,
                            contentDescription = if (isArabic) "القراء وتحميل التلاوات" else "Reciters & Offline Audio",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isArabic) selectedReciter.shortNameAr else selectedReciter.shortNameEn,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MushafInkDark
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudyAndTafsirView(
    surahNumber: Int,
    ayahs: List<AyahEntity>,
    currentlyPlayingAyah: Pair<Int, Int>?,
    activeTafsir: TafsirType,
    tafsirFontSize: Float,
    selectedReciter: QuranReciter,
    isAudioPlaying: Boolean,
    isAyahTafsirSpeaking: (AyahEntity) -> Boolean,
    isArabic: Boolean,
    strings: UiStrings,
    onSelectSurah: () -> Unit,
    onSwitchTafsir: (TafsirType) -> Unit,
    onFontDelta: (Float) -> Unit,
    onPlaySurahToggle: () -> Unit,
    onOpenReciters: () -> Unit,
    onAyahTap: (AyahEntity) -> Unit,
    onSpeakAyahTafsir: (AyahEntity) -> Unit,
    onDownloadPrompt: () -> Unit,
    modifier: Modifier = Modifier
) {
    val surahMeta = QuranMetadata.surahByNumber(surahNumber)
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = onSelectSurah) {
                        Text(if (isArabic) "سورة ${surahMeta.nameAr}" else surahMeta.nameEn)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onFontDelta(-2f) }) {
                            Icon(Icons.Rounded.Remove, contentDescription = null)
                        }
                        Text("${tafsirFontSize.toInt()}sp", style = MaterialTheme.typography.labelMedium)
                        IconButton(onClick = { onFontDelta(2f) }) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onPlaySurahToggle,
                        enabled = ayahs.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(
                            if (isAudioPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (isArabic) {
                                if (isAudioPlaying) "إيقاف" else "تلاوة متصلة"
                            } else {
                                if (isAudioPlaying) "Stop" else "Play Continuous"
                            }
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenReciters,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Headphones, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isArabic) "${selectedReciter.nameAr} • بدون نت" else "${selectedReciter.nameEn} • Offline",
                            maxLines = 1
                        )
                    }
                }
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = activeTafsir == TafsirType.MUYASSAR,
                        onClick = { onSwitchTafsir(TafsirType.MUYASSAR) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) {
                        Text(strings.tafsirMuyassar)
                    }
                    SegmentedButton(
                        selected = activeTafsir == TafsirType.TANTAWI,
                        onClick = { onSwitchTafsir(TafsirType.TANTAWI) },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) {
                        Text(strings.tafsirTantawi)
                    }
                }
            }
        }

        if (ayahs.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(if (isArabic) "السورة غير محملة محلياً بعد" else "Surah not cached offline yet")
                    Button(onClick = onDownloadPrompt) {
                        Text(strings.downloadFullQuran)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(ayahs, key = { "${it.surahNumber}:${it.ayahNumber}" }) { ayah ->
                    val isPlayingThisAyah = currentlyPlayingAyah?.first == ayah.surahNumber &&
                        currentlyPlayingAyah.second == ayah.ayahNumber
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAyahTap(ayah) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (isPlayingThisAyah) {
                                EmeraldPrimary.copy(alpha = 0.08f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        border = BorderStroke(
                            if (isPlayingThisAyah) 1.5.dp else 1.dp,
                            if (isPlayingThisAyah) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isArabic) {
                                        "الآية ${ArabicNormalizer.toArabicDigits(ayah.ayahNumber)}"
                                    } else {
                                        "Ayah ${ayah.ayahNumber}"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldPrimary
                                )
                                val isSpeakingThisAyahTafsir = isAyahTafsirSpeaking(ayah)
                                IconButton(
                                    onClick = { onSpeakAyahTafsir(ayah) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        if (isSpeakingThisAyahTafsir) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                        contentDescription = if (isSpeakingThisAyahTafsir) {
                                            if (isArabic) "إيقاف" else "Stop"
                                        } else {
                                            strings.listenTafsir
                                        },
                                        tint = if (isSpeakingThisAyahTafsir) MaterialTheme.colorScheme.error else EmeraldPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (isArabic) {
                                Text(
                                    text = "${ArabicNormalizer.formatForUthmanicHafsFont(ayah.textUthmani)}\u00A0${ArabicNormalizer.toArabicDigits(ayah.ayahNumber)}",
                                    fontFamily = UthmanicHafsFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 25.sp,
                                    lineHeight = 40.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (activeTafsir == TafsirType.MUYASSAR) ayah.tafsirMuyassar else ayah.tafsirTantawi,
                                    fontSize = tafsirFontSize.sp,
                                    lineHeight = (tafsirFontSize * 1.55f).sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            } else {
                                Text(
                                    text = ArabicNormalizer.formatForUthmanicHafsFont(ayah.textUthmani),
                                    fontFamily = UthmanicHafsFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp,
                                    lineHeight = 34.sp,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                )
                                if (ayah.textEn.isNotBlank()) {
                                    Text(
                                        text = "${ayah.textEn} (${ayah.ayahNumber})",
                                        fontFamily = FontFamily.Serif,
                                        fontSize = 16.sp,
                                        lineHeight = 25.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                val enTafsir = if (activeTafsir == TafsirType.MUYASSAR) {
                                    ayah.tafsirMuyassarEn
                                } else {
                                    ayah.tafsirTantawiEn
                                }
                                Text(
                                    text = enTafsir.ifBlank {
                                        "Tap this verse or speaker icon to load and hear its English Tafsir."
                                    },
                                    fontSize = tafsirFontSize.sp,
                                    lineHeight = (tafsirFontSize * 1.5f).sp,
                                    color = if (enTafsir.isNotBlank()) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
