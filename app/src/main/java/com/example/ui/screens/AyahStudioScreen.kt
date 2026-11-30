package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AiImageModelOption
import com.example.data.model.AppLanguage
import com.example.data.model.StudioAspectRatio
import com.example.data.model.StudioTheme
import com.example.ui.MainViewModel
import com.example.ui.StudioAiImageState
import com.example.ui.UiStrings
import com.example.ui.components.ApiKeyConfigDialog
import com.example.util.AyahCardRenderer

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AyahStudioScreen(
    viewModel: MainViewModel,
    strings: UiStrings,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val ayahText by viewModel.studioAyahText.collectAsStateWithLifecycle()
    val surahBadge by viewModel.studioSurahBadge.collectAsStateWithLifecycle()
    val tafsirSnippet by viewModel.studioTafsirSnippet.collectAsStateWithLifecycle()
    val theme by viewModel.studioTheme.collectAsStateWithLifecycle()
    val ratio by viewModel.studioRatio.collectAsStateWithLifecycle()
    val selectedAiModel by viewModel.studioAiModel.collectAsStateWithLifecycle()
    val aiImageState by viewModel.studioAiImageState.collectAsStateWithLifecycle()
    val generatedGallery by viewModel.generatedArtGallery.collectAsStateWithLifecycle()
    val apiKeySaveState by viewModel.apiKeySaveState.collectAsStateWithLifecycle()

    val isArabic = prefs.language == AppLanguage.AR
    val hasCustomKey = prefs.customGeminiApiKey.isNotBlank()
    var fontSizeSp by rememberSaveable { mutableFloatStateOf(24f) }
    var goldAccent by rememberSaveable { mutableStateOf(true) }
    var includeTafsir by rememberSaveable { mutableStateOf(true) }
    var customArtPrompt by rememberSaveable { mutableStateOf("") }
    var showModelMenu by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var showApiKeyDialog by remember { mutableStateOf(false) }

    val previewBitmap: Bitmap = remember(
        ayahText, surahBadge, tafsirSnippet, theme, ratio, fontSizeSp, goldAccent, includeTafsir
    ) {
        AyahCardRenderer.renderCardBitmap(
            context = context,
            ayahText = ayahText.ifBlank { "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ" },
            surahBadge = surahBadge,
            tafsirSnippet = if (includeTafsir) tafsirSnippet else null,
            theme = theme,
            ratio = ratio,
            fontSizeSp = fontSizeSp,
            goldAccent = goldAccent
        )
    }

    val orderedRatios = listOf(
        StudioAspectRatio.SQUARE,
        StudioAspectRatio.PORTRAIT,
        StudioAspectRatio.CLASSIC,
        StudioAspectRatio.LANDSCAPE,
        StudioAspectRatio.STORY
    )

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. AI Visual Art Generator Card (matching Screenshot 5)
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Model Selector Label & API Key Trigger
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.aiModelLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            OutlinedButton(
                                onClick = {
                                    viewModel.resetApiKeySaveState()
                                    showApiKeyDialog = true
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (hasCustomKey) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("studio_api_key_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Key,
                                    contentDescription = if (isArabic) "إعداد مفتاح API" else "Configure API Key",
                                    tint = if (hasCustomKey) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = when {
                                        hasCustomKey && isArabic -> "API مفعّل"
                                        hasCustomKey -> "API Active"
                                        isArabic -> "مفتاح API"
                                        else -> "API Key"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (hasCustomKey) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Box {
                            Surface(
                                color = MaterialTheme.colorScheme.background,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showModelMenu = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isArabic) selectedAiModel.labelAr else selectedAiModel.labelEn,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showModelMenu,
                                onDismissRequest = { showModelMenu = false }
                            ) {
                                AiImageModelOption.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(if (isArabic) option.labelAr else option.labelEn) },
                                        onClick = {
                                            viewModel.setStudioAiModel(option)
                                            showModelMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Aspect Ratio Segmented Bar (matching Screenshot 5: 1:1 | 3:4 | 4:3 | 16:9 | 9:16)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = strings.aspectRatioLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.background,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                orderedRatios.forEach { r ->
                                    val selected = ratio == r
                                    Surface(
                                        color = if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                                        shape = RoundedCornerShape(9.dp),
                                        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(9.dp))
                                            .clickable { viewModel.setStudioRatio(r) }
                                    ) {
                                        Text(
                                            text = r.id,
                                            textAlign = TextAlign.Center,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Optional Scene Prompt
                    OutlinedTextField(
                        value = customArtPrompt,
                        onValueChange = { customArtPrompt = it },
                        placeholder = {
                            Text(
                                if (isArabic) "وصف إضافي للوحة (اختياري — مثل: مئذنة في الفجر بزخرفة أندلسية)..."
                                else "Optional visual art prompt..."
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 2
                    )

                    // Generate Visual Art CTA Button
                    Button(
                        onClick = { viewModel.generateStudioArt(customArtPrompt) },
                        enabled = aiImageState !is StudioAiImageState.Loading,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("studio_generate_ai_button")
                    ) {
                        if (aiImageState is StudioAiImageState.Loading) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isArabic) "جارٍ توليد اللوحة..." else "Generating...",
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = strings.generateVisualArt,
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (aiImageState is StudioAiImageState.Error) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = (aiImageState as StudioAiImageState.Error).message,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                TextButton(
                                    onClick = {
                                        viewModel.resetApiKeySaveState()
                                        showApiKeyDialog = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (isArabic) "إدخال / تعديل مفتاح Gemini API" else "Enter / Edit Gemini API Key",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Generated Art Gallery Card (matching Screenshot 5)
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (generatedGallery.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 34.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = strings.generatedGalleryTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = strings.generatedGalleryEmpty,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = strings.generatedGalleryTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        generatedGallery.forEachIndexed { idx, bmp ->
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Generated Islamic Art ${idx + 1}",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp)),
                                contentScale = ContentScale.FillWidth
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val ok = AyahCardRenderer.saveBitmapToGallery(
                                            context, bmp, "ai_art_${System.currentTimeMillis()}"
                                        )
                                        exportMessage = if (ok) strings.savedSuccess else "Failed to save"
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.saveToGallery)
                                }
                                OutlinedButton(
                                    onClick = { AyahCardRenderer.shareBitmap(context, bmp, surahBadge) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.shareCard)
                                }
                            }
                        }
                    }
                }
            }

            // 3. Instant Offline Ayah Card Designer (always works locally for Mushaf "Create Visual Card")
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            Text(
                text = if (isArabic) "مصمم بطاقة الآية الفوري (تصدير ومشاركة)" else "Instant Ayah Card Designer",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            val previewRatio = ratio.widthPx.toFloat() / ratio.heightPx.toFloat()
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = strings.studioTitle,
                    modifier = Modifier
                        .widthIn(max = 340.dp)
                        .fillMaxWidth()
                        .aspectRatio(previewRatio)
                        .clip(RoundedCornerShape(18.dp)),
                    contentScale = ContentScale.Fit
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        val ok = AyahCardRenderer.saveBitmapToGallery(
                            context, previewBitmap, "ayah_${System.currentTimeMillis()}"
                        )
                        exportMessage = if (ok) strings.savedSuccess else "Failed to save"
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("studio_save_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.saveToGallery)
                }
                OutlinedButton(
                    onClick = {
                        AyahCardRenderer.shareBitmap(context, previewBitmap, surahBadge)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("studio_share_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.shareCard)
                }
            }

            if (exportMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = exportMessage!!,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StudioTheme.entries.forEach { t ->
                            FilterChip(
                                selected = theme == t,
                                onClick = { viewModel.setStudioTheme(t) },
                                label = { Text(if (isArabic) t.nameAr else t.nameEn) }
                            )
                        }
                    }

                    Column {
                        Text(
                            text = "${strings.fontSizeLabel}: ${fontSizeSp.toInt()}sp",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = fontSizeSp,
                            onValueChange = { fontSizeSp = it },
                            valueRange = 16f..34f
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.showTafsirOnCard, style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = includeTafsir, onCheckedChange = { includeTafsir = it })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (isArabic) "زخرفة ذهبية للحدود" else "Gold Accent Frame",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(checked = goldAccent, onCheckedChange = { goldAccent = it })
                    }

                    OutlinedTextField(
                        value = ayahText,
                        onValueChange = { viewModel.updateStudioContent(it, surahBadge, tafsirSnippet) },
                        label = { Text(strings.ayahLabel) },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 3
                    )

                    OutlinedTextField(
                        value = surahBadge,
                        onValueChange = { viewModel.updateStudioContent(ayahText, it, tafsirSnippet) },
                        label = { Text(strings.surahLabel) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    if (includeTafsir) {
                        OutlinedTextField(
                            value = tafsirSnippet,
                            onValueChange = { viewModel.updateStudioContent(ayahText, surahBadge, it) },
                            label = { Text(strings.tafsirMuyassar) },
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 3
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showApiKeyDialog) {
        ApiKeyConfigDialog(
            currentKey = prefs.customGeminiApiKey,
            saveState = apiKeySaveState,
            isArabic = isArabic,
            onSave = { viewModel.saveCustomGeminiApiKey(it) },
            onClear = { viewModel.clearCustomGeminiApiKey() },
            onDismiss = {
                viewModel.resetApiKeySaveState()
                showApiKeyDialog = false
            }
        )
    }
}
