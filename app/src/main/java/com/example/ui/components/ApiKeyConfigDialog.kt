package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.ApiKeySaveState

@Composable
fun ApiKeyConfigDialog(
    currentKey: String,
    saveState: ApiKeySaveState,
    isArabic: Boolean,
    onSave: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    var keyInput by rememberSaveable(currentKey) { mutableStateOf(currentKey) }
    var revealKey by remember { mutableStateOf(false) }

    LaunchedEffect(saveState) {
        if (saveState is ApiKeySaveState.Saved) {
            onDismiss()
        }
    }

    val maskedCurrent = remember(currentKey) {
        if (currentKey.length >= 10) {
            "${currentKey.take(6)}••••••${currentKey.takeLast(4)}"
        } else if (currentKey.isNotBlank()) {
            "••••••"
        } else {
            ""
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (saveState !is ApiKeySaveState.Validating) onDismiss()
        },
        icon = {
            Icon(
                imageVector = Icons.Rounded.Key,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (isArabic) "مفتاح Gemini API الشخصي" else "Personal Gemini API Key",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isArabic) {
                        "أضف مفتاح Gemini API الخاص بك من Google AI Studio ليتم استخدامه مباشرة في المُفسّر الذكي واستوديو الآيات على هاتفك. يُحفظ المفتاح محلياً على جهازك فقط."
                    } else {
                        "Enter your personal Gemini API key from Google AI Studio to power AI Scholar and Ayah Studio directly on your device. Stored locally only."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (maskedCurrent.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isArabic) "مفعّل حالياً: $maskedCurrent" else "Active key: $maskedCurrent",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text(if (isArabic) "مفتاح Gemini API" else "Gemini API Key") },
                    placeholder = { Text("AIzaSy...") },
                    singleLine = true,
                    visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(
                            onClick = { revealKey = !revealKey },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (revealKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (isArabic) "إظهار أو إخفاء المفتاح" else "Toggle key visibility"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("api_key_input")
                )

                if (saveState is ApiKeySaveState.Error) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = saveState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (currentKey.isNotBlank()) {
                    OutlinedButton(
                        onClick = onClear,
                        enabled = saveState !is ApiKeySaveState.Validating,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("clear_api_key_button")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isArabic) "مسح المفتاح (العودة للافتراضي)" else "Clear Key (Use Default)")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(keyInput) },
                enabled = keyInput.isNotBlank() && saveState !is ApiKeySaveState.Validating,
                modifier = Modifier.testTag("save_api_key_button")
            ) {
                if (saveState is ApiKeySaveState.Validating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (isArabic) "جارٍ التحقق..." else "Verifying...")
                } else {
                    Text(if (isArabic) "حفظ وتفعيل" else "Save & Enable")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = saveState !is ApiKeySaveState.Validating,
                modifier = Modifier.testTag("close_api_key_dialog_button")
            ) {
                Text(if (isArabic) "إلغاء" else "Cancel")
            }
        }
    )
}
