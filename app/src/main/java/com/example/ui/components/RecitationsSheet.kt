package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.QuranReciter
import com.example.data.network.RecitationDownloadState
import com.example.data.network.ReciterStorageStats
import com.example.data.seed.QuranMetadata
import com.example.util.ArabicNormalizer
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecitationsBottomSheet(
    selectedReciter: QuranReciter,
    reciterStatsMap: Map<QuranReciter, ReciterStorageStats>,
    downloadState: RecitationDownloadState,
    currentPageNumber: Int,
    currentSurahNumber: Int,
    hasCurrentPageAyahs: Boolean,
    isArabic: Boolean,
    onSelectReciter: (QuranReciter) -> Unit,
    onDownloadCurrentPage: () -> Unit,
    onDownloadSurah: (Int) -> Unit,
    onDownloadFullQuran: () -> Unit,
    onCancelDownload: () -> Unit,
    onDeleteReciterDownloads: (QuranReciter) -> Unit,
    onDeleteSurahDownloads: (QuranReciter, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var surahFilter by rememberSaveable { mutableStateOf("") }
    var confirmClearReciter by remember { mutableStateOf(false) }

    val selectedStats = reciterStatsMap[selectedReciter]
    val selectedDownloadedCount = selectedStats?.downloadedAyahCount ?: 0
    val selectedBytes = selectedStats?.totalBytes ?: 0L
    val totalQuranAyahs = remember { QuranMetadata.surahs.sumOf { it.ayahCount } }
    val currentSurahMeta = remember(currentSurahNumber) { QuranMetadata.surahByNumber(currentSurahNumber) }

    val filteredSurahs = remember(surahFilter) {
        val q = ArabicNormalizer.stripDiacritics(surahFilter).lowercase().trim()
        if (q.isEmpty()) {
            QuranMetadata.surahs
        } else {
            QuranMetadata.surahs.filter {
                ArabicNormalizer.stripDiacritics(it.nameAr).contains(q) ||
                    it.nameEn.lowercase().contains(q) ||
                    it.number.toString() == q
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Headphones,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Column {
                        Text(
                            text = if (isArabic) "القرّاء والتلاوات بدون نت" else "Reciters & Offline Audio",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isArabic) {
                                "اختر القارئ وحمّل السور أو الصفحة للاستماع دون إنترنت"
                            } else {
                                "Choose a reciter & download pages or surahs offline"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = if (isArabic) "إغلاق" else "Close"
                    )
                }
            }

            // 4 Famous Reciters Grid
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                QuranReciter.entries.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { reciter ->
                            val isSelected = reciter == selectedReciter
                            val stats = reciterStatsMap[reciter]
                            val downloaded = stats?.downloadedAyahCount ?: 0
                            val sizeLabel = formatBytesCompact(stats?.totalBytes ?: 0L)
                            Surface(
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        confirmClearReciter = false
                                        onSelectReciter(reciter)
                                    }
                                    .testTag("reciter_card_${reciter.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isArabic) reciter.nameAr else reciter.nameEn,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isSelected) {
                                            Icon(
                                                Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (isArabic) {
                                            "${reciter.subtitleAr} • $downloaded/$totalQuranAyahs"
                                        } else {
                                            "${reciter.subtitleEn} • $downloaded/$totalQuranAyahs"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    if (downloaded > 0) {
                                        Text(
                                            text = if (isArabic) "محفوظ: $sizeLabel" else "Saved: $sizeLabel",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Active Download Banner / Controls
            when (downloadState) {
                is RecitationDownloadState.Downloading -> {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isArabic) downloadState.scopeLabelAr else downloadState.scopeLabelEn,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${downloadState.completedCount}/${downloadState.totalCount} (${downloadState.progressPercent}%)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { downloadState.progressPercent / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                OutlinedButton(
                                    onClick = onCancelDownload,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("cancel_recitation_download_button")
                                ) {
                                    Text(if (isArabic) "إلغاء التحميل" else "Cancel Download")
                                }
                            }
                        }
                    }
                }
                is RecitationDownloadState.Completed -> {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.CloudDone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isArabic) {
                                    "اكتمل تحميل ${downloadState.downloadedCount} آية بصوت ${downloadState.reciter.nameAr} للعمل بدون نت."
                                } else {
                                    "Downloaded ${downloadState.downloadedCount} ayahs (${downloadState.reciter.nameEn}) for offline listening."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                is RecitationDownloadState.Error -> {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = downloadState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                RecitationDownloadState.Idle -> Unit
            }

            // Quick Actions Row
            if (downloadState !is RecitationDownloadState.Downloading) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (hasCurrentPageAyahs) {
                        Button(
                            onClick = onDownloadCurrentPage,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("download_current_page_audio_button")
                        ) {
                            Icon(Icons.Rounded.DownloadForOffline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isArabic) "تحميل صفحة $currentPageNumber" else "Download Page $currentPageNumber")
                        }
                    }

                    OutlinedButton(
                        onClick = { onDownloadSurah(currentSurahNumber) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("download_current_surah_audio_button")
                    ) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (isArabic) "تحميل سورة ${currentSurahMeta.nameAr}" else "Download ${currentSurahMeta.nameEn}"
                        )
                    }

                    OutlinedButton(
                        onClick = onDownloadFullQuran,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("download_full_quran_audio_button")
                    ) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isArabic) "تحميل القرآن كاملاً" else "Download Full Quran")
                    }

                    if (selectedDownloadedCount > 0) {
                        if (!confirmClearReciter) {
                            TextButton(
                                onClick = { confirmClearReciter = true },
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (isArabic) "حذف المحفوظ (${formatBytesCompact(selectedBytes)})" else "Clear (${formatBytesCompact(selectedBytes)})"
                                )
                            }
                        } else {
                            Button(
                                onClick = {
                                    confirmClearReciter = false
                                    onDeleteReciterDownloads(selectedReciter)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(if (isArabic) "تأكيد الحذف" else "Confirm Delete", color = Color.White)
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // Search & Surah List for Individual Surah Offline Downloads
            OutlinedTextField(
                value = surahFilter,
                onValueChange = { surahFilter = it },
                placeholder = {
                    Text(if (isArabic) "ابحث عن سورة لتحميل تلاوتها بدون نت..." else "Search Surah to download offline...")
                },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filteredSurahs, key = { it.number }) { surah ->
                    val cachedInSurah = selectedStats?.perSurahCount?.get(surah.number) ?: 0
                    val isSurahComplete = cachedInSurah >= surah.ayahCount
                    val isDownloadingNow = downloadState is RecitationDownloadState.Downloading

                    Surface(
                        color = if (isSurahComplete) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("${surah.number}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Column {
                                    Text(
                                        text = if (isArabic) "سورة ${surah.nameAr}" else surah.nameEn,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = when {
                                            isSurahComplete && isArabic -> "محمّلة بالكامل بدون نت (${surah.ayahCount} آية)"
                                            isSurahComplete -> "Downloaded offline (${surah.ayahCount} ayahs)"
                                            cachedInSurah > 0 && isArabic -> "محمّل $cachedInSurah / ${surah.ayahCount} آية"
                                            cachedInSurah > 0 -> "Downloaded $cachedInSurah / ${surah.ayahCount} ayahs"
                                            isArabic -> "${surah.ayahCount} آية"
                                            else -> "${surah.ayahCount} ayahs"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isSurahComplete) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (cachedInSurah > 0 && !isDownloadingNow) {
                                    IconButton(
                                        onClick = { onDeleteSurahDownloads(selectedReciter, surah.number) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = if (isArabic) "حذف تلاوة السورة" else "Delete surah audio",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (isSurahComplete) {
                                    Box(
                                        modifier = Modifier.size(48.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.CloudDone,
                                            contentDescription = if (isArabic) "محمّلة" else "Downloaded",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = { onDownloadSurah(surah.number) },
                                        enabled = !isDownloadingNow,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("download_surah_${surah.number}_button")
                                    ) {
                                        Icon(
                                            Icons.Rounded.CloudDownload,
                                            contentDescription = if (isArabic) "تحميل السورة" else "Download surah",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}

private fun formatBytesCompact(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb < 1.0) {
        val kb = (bytes / 1024L).coerceAtLeast(1L)
        "$kb KB"
    } else {
        String.format(Locale.US, "%.1f MB", mb)
    }
}
