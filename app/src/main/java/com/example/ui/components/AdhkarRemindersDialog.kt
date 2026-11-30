package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.UserPrefsState

@Composable
fun AdhkarRemindersDialog(
    prefs: UserPrefsState,
    isArabic: Boolean,
    onSaveMorning: (enabled: Boolean, hour: Int, minute: Int, spoken: Boolean) -> Unit,
    onSaveEvening: (enabled: Boolean, hour: Int, minute: Int, spoken: Boolean) -> Unit,
    onTestMorning: () -> Unit,
    onTestEvening: () -> Unit,
    onDismiss: () -> Unit
) {
    var morningEnabled by remember(prefs.morningAdhkarEnabled) { mutableStateOf(prefs.morningAdhkarEnabled) }
    var morningHour by remember(prefs.morningAdhkarHour) { mutableIntStateOf(prefs.morningAdhkarHour) }
    var morningMinute by remember(prefs.morningAdhkarMinute) { mutableIntStateOf(prefs.morningAdhkarMinute) }
    var morningSpoken by remember(prefs.morningAdhkarSpoken) { mutableStateOf(prefs.morningAdhkarSpoken) }

    var eveningEnabled by remember(prefs.eveningAdhkarEnabled) { mutableStateOf(prefs.eveningAdhkarEnabled) }
    var eveningHour by remember(prefs.eveningAdhkarHour) { mutableIntStateOf(prefs.eveningAdhkarHour) }
    var eveningMinute by remember(prefs.eveningAdhkarMinute) { mutableIntStateOf(prefs.eveningAdhkarMinute) }
    var eveningSpoken by remember(prefs.eveningAdhkarSpoken) { mutableStateOf(prefs.eveningAdhkarSpoken) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Rounded.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (isArabic) "تنبيهات أذكار الصباح والمساء اليومية" else "Daily Morning & Evening Adhkar",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = if (isArabic) {
                        "ضبط أوقات التنبيهات اليومية لأذكار الصباح والمساء، مع إمكانية جعلها منطوقة (صوتية) أو صامتة."
                    } else {
                        "Configure daily reminder times and alert modes (spoken or silent)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // 1. Morning Adhkar Section
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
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
                                text = if (isArabic) "☀️ أذكار الصباح" else "☀️ Morning Adhkar",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Switch(
                                checked = morningEnabled,
                                onCheckedChange = { morningEnabled = it },
                                modifier = Modifier.testTag("morning_adhkar_switch")
                            )
                        }

                        if (morningEnabled) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = String.format(java.util.Locale.US, "%02d:%02d", morningHour, morningMinute),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    OutlinedButton(
                                        onClick = { morningHour = if (morningHour == 0) 23 else morningHour - 1 },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) { Text(if (isArabic) "-ساعة" else "-1h", style = MaterialTheme.typography.labelSmall) }
                                    OutlinedButton(
                                        onClick = { morningHour = (morningHour + 1) % 24 },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) { Text(if (isArabic) "+ساعة" else "+1h", style = MaterialTheme.typography.labelSmall) }
                                    OutlinedButton(
                                        onClick = {
                                            val newMin = morningMinute - 15
                                            morningMinute = if (newMin < 0) newMin + 60 else newMin
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) { Text(if (isArabic) "-15د" else "-15m", style = MaterialTheme.typography.labelSmall) }
                                    OutlinedButton(
                                        onClick = { morningMinute = (morningMinute + 15) % 60 },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) { Text(if (isArabic) "+15د" else "+15m", style = MaterialTheme.typography.labelSmall) }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        if (morningSpoken) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                                        contentDescription = null,
                                        tint = if (morningSpoken) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (isArabic) {
                                            if (morningSpoken) "تشغيل الصوت عند التنبيه" else "تنبيه صامت (إشعار فقط)"
                                        } else {
                                            if (morningSpoken) "Play audio on reminder" else "Silent (Notification only)"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Switch(
                                    checked = morningSpoken,
                                    onCheckedChange = { morningSpoken = it },
                                    modifier = Modifier.testTag("morning_spoken_switch")
                                )
                            }

                            OutlinedButton(
                                onClick = onTestMorning,
                                modifier = Modifier.fillMaxWidth().height(36.dp)
                            ) {
                                Text(if (isArabic) "تجربة تنبيه الصباح الآن" else "Test Morning Alert")
                            }
                        }
                    }
                }

                // 2. Evening Adhkar Section
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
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
                                text = if (isArabic) "🌙 أذكار المساء" else "🌙 Evening Adhkar",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Switch(
                                checked = eveningEnabled,
                                onCheckedChange = { eveningEnabled = it },
                                modifier = Modifier.testTag("evening_adhkar_switch")
                            )
                        }

                        if (eveningEnabled) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = String.format(java.util.Locale.US, "%02d:%02d", eveningHour, eveningMinute),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    OutlinedButton(
                                        onClick = { eveningHour = if (eveningHour == 0) 23 else eveningHour - 1 },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) { Text(if (isArabic) "-ساعة" else "-1h", style = MaterialTheme.typography.labelSmall) }
                                    OutlinedButton(
                                        onClick = { eveningHour = (eveningHour + 1) % 24 },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) { Text(if (isArabic) "+ساعة" else "+1h", style = MaterialTheme.typography.labelSmall) }
                                    OutlinedButton(
                                        onClick = {
                                            val newMin = eveningMinute - 15
                                            eveningMinute = if (newMin < 0) newMin + 60 else newMin
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) { Text(if (isArabic) "-15د" else "-15m", style = MaterialTheme.typography.labelSmall) }
                                    OutlinedButton(
                                        onClick = { eveningMinute = (eveningMinute + 15) % 60 },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) { Text(if (isArabic) "+15د" else "+15m", style = MaterialTheme.typography.labelSmall) }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        if (eveningSpoken) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                                        contentDescription = null,
                                        tint = if (eveningSpoken) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (isArabic) {
                                            if (eveningSpoken) "تشغيل الصوت عند التنبيه" else "تنبيه صامت (إشعار فقط)"
                                        } else {
                                            if (eveningSpoken) "Play audio on reminder" else "Silent (Notification only)"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Switch(
                                    checked = eveningSpoken,
                                    onCheckedChange = { eveningSpoken = it },
                                    modifier = Modifier.testTag("evening_spoken_switch")
                                )
                            }

                            OutlinedButton(
                                onClick = onTestEvening,
                                modifier = Modifier.fillMaxWidth().height(36.dp)
                            ) {
                                Text(if (isArabic) "تجربة تنبيه المساء الآن" else "Test Evening Alert")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveMorning(morningEnabled, morningHour, morningMinute, morningSpoken)
                    onSaveEvening(eveningEnabled, eveningHour, eveningMinute, eveningSpoken)
                    onDismiss()
                },
                modifier = Modifier.testTag("save_adhkar_reminders_button")
            ) {
                Text(if (isArabic) "حفظ وتفعيل الأوقات" else "Save & Schedule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isArabic) "إلغاء" else "Cancel")
            }
        }
    )
}
